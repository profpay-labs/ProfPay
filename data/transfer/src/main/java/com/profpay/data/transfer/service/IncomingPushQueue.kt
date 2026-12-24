package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.IncomingPush
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.domain.transfer.usecase.ProcessIncomingPushes
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class IncomingPushQueue @Inject constructor(
    private val db: AppDatabase,
    private val verifier: TransferReceiptVerifier,
    private val centralAddresses: CentralAddressLocalRepository,
    private val transfers: IncomingTransactionProcessor,
    private val privacy: WalletPrivacy,
    private val amlSettings: AutoAmlSettingsRepository,
    private val delivery: NotificationDelivery,
    private val effects: Effects,
) : ProcessIncomingPushes.Queue {
    interface Effects {
        fun scheduleAutomaticAml()
        fun scheduleBalanceRefresh()
        fun showNotice(notice: IncomingTransferNotice, deliveryId: String): Boolean
    }

    private val processing = Mutex()
    private val pushes get() = db.getIncomingPushDao()

    suspend fun enqueue(event: IncomingTransferPush): Boolean {
        if (event.targetAddress != event.to || event.blockTimestamp <= 0 ||
            event.txId.length != 64 || event.amount.length !in 1..78 ||
            event.from.length != 34 || event.to.length != 34
        ) return false

        val amount = event.amount.toBigIntegerOrNull()?.takeIf { it.signum() > 0 } ?: return false
        val eventKey = event.eventKey ?: "legacy"
        if (eventKey.length !in 1..73) return false

        val reserve = event.systemTrx
        if (event.token !in SUPPORTED_TOKENS || (reserve && event.token != "TRX")) return false

        val walletId = recipientWallet(event.to, reserve) ?: return false
        val now = System.currentTimeMillis()

        pushes.enqueue(
            IncomingPush(
                txId = event.txId.lowercase(),
                eventKey = eventKey,
                sender = event.from,
                recipient = event.to,
                token = event.token,
                amount = amount.toString(),
                blockTimestamp = event.blockTimestamp,
                walletId = walletId,
                appId = db.getProfileDao().getSavedAppId(),
                allowPayments = paymentsAllowed(reserve),
                receivedAt = now,
                retryAt = now,
            ),
        )

        return true
    }

    override suspend fun drain(): Boolean = processing.withLock {
        val batch = pushes.ready(System.currentTimeMillis(), BATCH_SIZE)
        for (push in batch) {
            try {
                process(push)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: TronUnavailableException) {
                // Все RPC недоступны. Следующий запуск продолжит с той же записи.
                return@withLock true
            } catch (error: Exception) {
                Log.w("IncomingPush", "Обработка отложена (${error.javaClass.simpleName})")
                defer(push)
            }
        }

        pushes.hasPending()
    }

    private suspend fun process(push: IncomingPush) {
        if (!stillOwned(push)) {
            pushes.remove(push.id)
            return
        }

        val trustedKey = push.verifiedKey?.takeIf { it.startsWith(TRUSTED_RECEIPT_PREFIX) }
            ?.removePrefix(TRUSTED_RECEIPT_PREFIX)
        val key = trustedKey ?: when (val result = verifier.verify(push.claim())) {
            is TransferVerification.Confirmed -> {
                pushes.confirm(push.id, TRUSTED_RECEIPT_PREFIX + result.eventKey)
                result.eventKey
            }
            TransferVerification.Unavailable -> {
                defer(push)
                return
            }
            TransferVerification.AwaitingReceipt -> {
                if (System.currentTimeMillis() - push.receivedAt >= RECEIPT_WAIT_LIMIT) {
                    pushes.remove(push.id)
                } else {
                    defer(push)
                }
                return
            }
            TransferVerification.Rejected -> {
                pushes.remove(push.id)
                return
            }
        }

        if (stillOwned(push)) {
            saveTransfer(push, key)

            val saved = db.getTransactionsDao().events(push.txId, push.walletId).any {
                it.eventKey == key && it.receiverAddress == push.recipient &&
                    it.statusCode == TransactionStatusCode.SUCCESS.code
            }
            if (saved && stillOwned(push)) notifyIncoming(push, key)
        }

        pushes.remove(push.id)
    }

    private suspend fun saveTransfer(push: IncomingPush, key: String) {
        val reserve = push.walletId == 0L
        val allowPayments = push.allowPayments && paymentsAllowed(reserve)

        if (reserve) {
            transfers.processCentralAddressTransaction(
                push.txId, push.sender, push.recipient, push.amount, push.token, push.blockTimestamp, key,
                activateAddresses = allowPayments,
            )
        } else {
            transfers.processNewTransaction(
                push.txId, push.recipient, push.sender, push.recipient, push.amount, push.token, push.blockTimestamp,
                autoCheckAml = allowPayments,
                eventKey = key,
            )
            if (allowPayments) effects.scheduleAutomaticAml()
        }

        effects.scheduleBalanceRefresh()
    }

    private suspend fun notifyIncoming(push: IncomingPush, eventKey: String) {
        val notice = IncomingTransferNotice(
            key = "${push.txId}:$eventKey",
            sender = push.sender,
            token = push.token,
            amount = push.amount,
            systemTrx = push.walletId == 0L,
        )
        val hint = NotificationTransferHint(walletId = push.walletId, recipient = push.recipient, token = push.token)

        delivery.postOnce(notice.key, hint) { id -> effects.showNotice(notice, id) }
    }

    private suspend fun stillOwned(push: IncomingPush): Boolean =
        db.getProfileDao().getSavedAppId() == push.appId &&
            recipientWallet(push.recipient, reserve = push.walletId == 0L) == push.walletId

    private suspend fun recipientWallet(address: String, reserve: Boolean): Long? {
        val walletProfiles = db.getWalletProfileDao()
        if (reserve) {
            if (privacy.isPrivate() && !walletProfiles.hasAnyWalletProfile()) return null

            val summary = centralAddresses.observeSummary().first()
            return 0L.takeIf { summary?.address == address && summary.keyAvailable }
        }

        val walletId = db.getAddressDao().getAddressEntityByAddress(address)?.walletId ?: return null

        return walletId.takeIf { walletProfiles.getWalletNameById(it) != null }
    }

    private fun paymentsAllowed(reserve: Boolean): Boolean =
        !privacy.isPrivate() && (reserve || amlSettings.isEnabled())

    private suspend fun defer(push: IncomingPush) {
        pushes.defer(push.id, System.currentTimeMillis() + RETRY_DELAY)
    }

    private fun IncomingPush.claim() =
        TransferClaim(txId, verifiedKey ?: eventKey, sender, recipient, token, amount.toBigInteger(), blockTimestamp)

    private companion object {
        const val BATCH_SIZE = 20
        const val TRUSTED_RECEIPT_PREFIX = "tls:"
        val SUPPORTED_TOKENS = setOf("TRX", "USDT")
        val RETRY_DELAY = 30.seconds.inWholeMilliseconds
        val RECEIPT_WAIT_LIMIT = 7.days.inWholeMilliseconds
    }
}
