package com.profpay.data.transfer.service

import android.os.SystemClock
import android.util.Log
import androidx.room.withTransaction
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressActivation
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.Tron
import com.profpay.core.tron.model.SignedTransactionData
import com.profpay.data.transfer.api.Activation
import com.profpay.data.transfer.api.ActivationRequest
import com.profpay.data.transfer.api.ReserveAccess
import com.profpay.data.transfer.api.ReserveApi
import com.profpay.domain.transfer.usecase.ActivateSots
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import java.math.BigInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class SotActivation @Inject constructor(
    private val db: AppDatabase,
    private val auth: WalletAuthProvider,
    private val lock: AppLockManager,
    private val wallets: ActiveWalletManager,
    private val centralAddress: CentralAddressLocalRepository,
    private val tron: Tron,
    private val profiles: ProfileLocalRepository,
    private val funding: VerifyReserveFunding,
    factory: RetrofitFactory,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) : ActivateSots {
    private val api = factory.createAuthenticatedApi(ReserveApi::class.java)
    private val mutex = Mutex()
    private var nextSweepAt = 0L

    override suspend fun resume() {
        val session = lock.unlockedSession.value ?: return
        val wallet = wallets.activeWalletSelection.value
        if (wallet.walletId <= 0) return

        val owner = auth.getWalletAddress() ?: return
        val authorization = WalletRequestAuthorization(owner) {
            lock.unlockedSession.value === session &&
                wallets.activeWalletSelection.value === wallet &&
                auth.getWalletAddress() == owner
        }

        withContext(dispatcher) {
            mutex.withLock {
                if (authorization.isCurrent()) resumeQueue(authorization)
            }
        }
    }

    private suspend fun resumeQueue(authorization: WalletRequestAuthorization) {
        val payer = db.getWalletSyncDao().central() ?: return
        val dao = db.getAddressActivationDao()
        val now = SystemClock.elapsedRealtime()
        if (now < nextSweepAt) return
        nextSweepAt = now + 30_000L

        try {
            val local = dao.find(payer)
            if (local != null && !settleLocalPayment(local)) return

            val candidates = dao.queued(payer)
            if (candidates.isEmpty() || !authorization.isCurrent()) return

            val access = ReserveAccess(payer, profiles.getAppId(), checkNotNull(profiles.getDeviceToken()))
            val previous = api.activation(ActivationRequest(access), authorization).pending
            if (!authorization.isCurrent()) return

            if (previous != null) {
                val settled = runInterruptible {
                    tron.transactions.activationCanBeReleased(previous.txId, previous.expiresAt)
                }
                if (!settled) return
            }

            // Отсутствие аккаунта на отставшей ноде не даёт права заплатить повторно.
            val after = maxOf(local?.expiresAt ?: 0L, previous?.expiresAt ?: 0L)
            val address = findUnactivatedCell(candidates, payer, after, authorization) ?: return
            val balance = funding.availableBalance(payer) ?: return
            if (balance < MINIMUM_SYSTEM_BALANCE || !mayPay(authorization, payer, address)) return

            val fee = runInterruptible { tron.addressUtilities.getCreateNewAccountFeeInSystemContract() }
            val cost = fee + AMOUNT
            val signed = signPayment(authorization, payer, address) ?: return
            val payment = AddressActivation(payer, address, signed.txid, signed.expiresAtMillis, cost.toString())
            if (!reserveLocalPayment(payment, balance, authorization)) return
            if (!reserveOnServer(access, previous?.txId, payment, authorization)) return
            if (!mayPay(authorization, payer, address)) return

            runInterruptible { tron.transactions.broadcastSignedTrx(signed, authorization.isCurrent) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("SotActivation", "Activation deferred: ${error.javaClass.simpleName}")
        }
    }

    private suspend fun findUnactivatedCell(
        candidates: List<String>,
        payer: String,
        after: Long,
        authorization: WalletRequestAuthorization,
    ): String? {
        val dao = db.getAddressActivationDao()
        for (candidate in candidates) {
            if (!authorization.isCurrent()) return null
            if (!dao.isWalletCell(candidate)) {
                dao.finishRequest(payer, candidate)
                continue
            }

            val confirmed = tron.addressUtilities.isAddressActivatedOnSolidChain(candidate, after) ?: return null
            if (confirmed) {
                dao.finishRequest(payer, candidate)
                continue
            }

            if (!tron.addressUtilities.isAddressActivated(candidate)) return candidate
        }

        return null
    }

    private suspend fun reserveLocalPayment(
        payment: AddressActivation,
        balance: BigInteger,
        authorization: WalletRequestAuthorization,
    ): Boolean = db.withTransaction {
        if (!mayPay(authorization, payment.payer, payment.recipient)) return@withTransaction false

        val reserved = db.getTransferAttemptDao().reservedCommissions(payment.payer).sumOf { it.toBigInteger() }
        val cost = payment.cost.toBigInteger()
        if (balance - reserved < cost || !authorization.isCurrent()) return@withTransaction false

        db.getAddressActivationDao().claim(payment) != -1L
    }

    private suspend fun reserveOnServer(
        access: ReserveAccess,
        previousTxId: String?,
        payment: AddressActivation,
        authorization: WalletRequestAuthorization,
    ): Boolean {
        // Право отправки получает устройство, которое зарезервировало этот хеш на сервере.
        val next = Activation(payment.txId, payment.expiresAt)
        val acquired = try {
            if (!authorization.isCurrent()) throw WalletRequestAuthorizationRejected()

            api.activation(ActivationRequest(access, previousTxId, next), authorization).acquired
        } catch (_: WalletRequestAuthorizationRejected) {
            // Запрос точно не ушёл. При неизвестном результате блокировка остаётся до сверки.
            false
        }
        if (!acquired) db.getAddressActivationDao().remove(payment.payer, payment.txId)

        return acquired
    }

    private suspend fun mayPay(authorization: WalletRequestAuthorization, payer: String, recipient: String): Boolean =
        authorization.isCurrent() &&
            db.getWalletSyncDao().central() == payer &&
            db.getAddressActivationDao().isWalletCell(recipient) &&
            authorization.isCurrent()

    private suspend fun signPayment(
        authorization: WalletRequestAuthorization,
        payer: String,
        recipient: String,
    ): SignedTransactionData? {
        if (!authorization.isCurrent()) return null

        val central = centralAddress.get() ?: return null
        if (central.address != payer || !authorization.isCurrent()) return null

        val key = ByteUtils.parseHex(central.privateKey)

        return try {
            runInterruptible {
                if (!authorization.isCurrent()) return@runInterruptible null

                tron.transactions.getSignedTrxTransaction(payer, recipient, key, AMOUNT)
            }
        } finally {
            key.fill(0)
        }
    }

    private suspend fun settleLocalPayment(pending: AddressActivation): Boolean {
        val settled = runInterruptible {
            tron.transactions.activationCanBeReleased(pending.txId, pending.expiresAt)
        }
        if (!settled) return false

        // Нода должна дойти до срока действия подписи, прежде чем можно убрать сохранённую блокировку.
        val activated = tron.addressUtilities.isAddressActivatedOnSolidChain(pending.recipient, pending.expiresAt)
            ?: return false

        val dao = db.getAddressActivationDao()
        db.withTransaction {
            if (activated) dao.finishRequest(pending.payer, pending.recipient)
            dao.remove(pending.payer, pending.txId)
        }

        return true
    }

    private companion object {
        val MINIMUM_SYSTEM_BALANCE: BigInteger = BigInteger.valueOf(1_500_000)
        val AMOUNT: BigInteger = BigInteger.valueOf(1_000)
    }
}
