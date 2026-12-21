package com.profpay.data.transfer.service

import android.os.SystemClock
import android.util.Log
import androidx.room.withTransaction
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressActivation
import com.profpay.core.database.entities.wallet.AddressActivationRequest
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.tron.Tron
import com.profpay.data.transfer.api.Activation
import com.profpay.data.transfer.api.ActivationRequest
import com.profpay.data.transfer.api.ReserveAccess
import com.profpay.data.transfer.api.ReserveApi
import com.profpay.domain.transfer.usecase.ActivateSots
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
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
    private val addresses: AddressLocalRepository,
    private val centralAddress: CentralAddressLocalRepository,
    private val tron: Tron,
    private val profiles: ProfileLocalRepository,
    factory: RetrofitFactory,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
) : ActivateSots {
    private val api = factory.createAuthenticatedApi(ReserveApi::class.java)
    private val mutex = Mutex()
    private var nextSweepAt = 0L

    override suspend fun activate(targets: List<String>?) = withContext(dispatcher) {
        val central = centralAddress.get() ?: return@withContext
        if (!auth.hasWallet()) return@withContext

        val recipients = targets ?: addresses.getAllSotsWithTokensByBlockchain("Tron").map { it.address.address }
        db.getAddressActivationDao().enqueue(recipients.map { AddressActivationRequest(central.address, it) })
        resume()
    }

    suspend fun resume() = withContext(dispatcher) {
        mutex.withLock {
            val owner = auth.getWalletAddress() ?: return@withLock
            val central = centralAddress.get() ?: return@withLock
            val dao = db.getAddressActivationDao()
            val now = SystemClock.elapsedRealtime()
            if (now < nextSweepAt) return@withLock
            nextSweepAt = now + 30_000L

            try {
                val local = dao.find(central.address)
                local?.let { pending ->
                    val settled = runInterruptible {
                        tron.transactions.activationCanBeReleased(pending.txId, pending.expiresAt)
                    }
                    if (!settled) return@withLock
                    dao.remove(central.address, pending.txId)
                }

                val candidates = dao.queued(central.address)
                if (candidates.isEmpty()) return@withLock

                val access = ReserveAccess(central.address, profiles.getAppId(), checkNotNull(profiles.getDeviceToken()))
                val previous = api.activation(ActivationRequest(access)).pending
                if (previous != null) {
                    val settled = runInterruptible {
                        tron.transactions.activationCanBeReleased(previous.txId, previous.expiresAt)
                    }
                    if (!settled) return@withLock
                }

                val balance = runInterruptible { tron.addressUtilities.getTrxBalance(central.address) }
                if (balance < MINIMUM_SYSTEM_BALANCE) return@withLock

                // Отсутствие аккаунта на отставшей ноде не даёт права заплатить повторно.
                val after = maxOf(local?.expiresAt ?: 0L, previous?.expiresAt ?: 0L)
                val address = candidates.firstOrNull { candidate ->
                    val existing = addresses.getByAddress(candidate)
                    if (existing == null || existing.sotIndex <= 0) {
                        dao.finishRequest(central.address, candidate)
                        return@firstOrNull false
                    }

                    val confirmed = tron.addressUtilities.isAddressActivatedOnSolidChain(candidate, after)
                        ?: return@withLock
                    if (confirmed) {
                        dao.finishRequest(central.address, candidate)
                        return@firstOrNull false
                    }

                    !tron.addressUtilities.isAddressActivated(candidate)
                } ?: return@withLock

                val fee = runInterruptible { tron.addressUtilities.getCreateNewAccountFeeInSystemContract() }
                val cost = fee + AMOUNT
                val key = ByteUtils.parseHex(central.privateKey)
                val signed = try {
                    runInterruptible { tron.transactions.getSignedTrxTransaction(central.address, address, key, AMOUNT) }
                } finally {
                    key.fill(0)
                }

                val claimed = db.withTransaction {
                    if (auth.getWalletAddress() != owner) return@withTransaction false

                    val reserved = db.getTransferAttemptDao().reservedCommissions(central.address).sumOf { it.toBigInteger() }
                    if (balance - reserved < cost) return@withTransaction false

                    dao.claim(AddressActivation(central.address, address, signed.txid, signed.expiresAtMillis, cost.toString())) != -1L
                }
                if (!claimed) return@withLock

                // На сервер передаём только хеш и срок действия. Два телефона могут подписать
                // перевод одновременно, но в TRON его отправляет только победитель.
                val next = Activation(signed.txid, signed.expiresAtMillis)
                val result = api.activation(ActivationRequest(access, previous?.txId, next))
                if (!result.acquired) {
                    dao.remove(central.address, signed.txid)
                    return@withLock
                }
                if (auth.getWalletAddress() != owner || centralAddress.get()?.address != central.address) return@withLock

                // После таймаута не повторяем broadcast до сверки в Solidity.
                runInterruptible { tron.transactions.broadcastSignedTrx(signed) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("SotActivation", "Activation deferred: ${error.javaClass.simpleName}")
            }
        }
    }

    private companion object {
        val MINIMUM_SYSTEM_BALANCE: BigInteger = BigInteger.valueOf(1_500_000)
        val AMOUNT: BigInteger = BigInteger.valueOf(1_000)
    }
}
