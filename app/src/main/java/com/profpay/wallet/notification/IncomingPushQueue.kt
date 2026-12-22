package com.profpay.wallet.notification

import android.content.Context
import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.IncomingPush
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.tron.impl.ConfirmedTransferVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.service.IncomingTransactionProcessor
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.R
import com.profpay.wallet.security.EmergencyPrivacy
import com.profpay.wallet.workers.AutomaticAmlScheduler
import com.profpay.wallet.workers.BalanceRefreshScheduler
import com.profpay.wallet.workers.IncomingPushScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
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
    @param:ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val verifier: ConfirmedTransferVerifier,
    private val centralAddresses: CentralAddressLocalRepository,
    private val transfers: IncomingTransactionProcessor,
    private val scheduler: IncomingPushScheduler,
    private val automaticAml: AutomaticAmlScheduler,
    private val balanceRefresh: BalanceRefreshScheduler,
) {
    private val processing = Mutex()
    private val pushes get() = db.getIncomingPushDao()
    private val preferences by lazy {
        context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
    }

    suspend fun enqueue(event: PushEvent.NewTransaction) {
        if (event.targetAddress != event.to || event.blockTimestamp <= 0 ||
            event.txid.length != 64 || event.amount.length !in 1..78 ||
            event.from.length != 34 || event.to.length != 34
        ) return

        val amount = event.amount.toBigIntegerOrNull()?.takeIf { it.signum() > 0 } ?: return
        val eventKey = event.eventKey ?: "legacy"
        if (eventKey.length !in 1..73) return

        val reserve = event.type == RestTransactionType.CENTRAL
        if (reserve && event.token != TransactionToken.TRX) return

        val walletId = recipientWallet(event.to, reserve) ?: return
        val now = System.currentTimeMillis()

        pushes.enqueue(
            IncomingPush(
                txId = event.txid.lowercase(),
                eventKey = eventKey,
                sender = event.from,
                recipient = event.to,
                token = event.token.symbol,
                amount = amount.toString(),
                blockTimestamp = event.blockTimestamp,
                walletId = walletId,
                appId = db.getProfileDao().getSavedAppId(),
                allowPayments = paymentsAllowed(reserve),
                receivedAt = now,
                retryAt = now,
            ),
        )

        scheduler.request()
    }

    internal suspend fun drain(): Boolean = processing.withLock {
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

        val key = push.verifiedKey ?: when (val result = verifier.verify(push.claim())) {
            is TransferVerification.Confirmed -> {
                pushes.confirm(push.id, result.eventKey)
                result.eventKey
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
            if (saved && stillOwned(push)) notifyIncoming(push.incomeNotice(key))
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
            if (allowPayments) automaticAml.request()
        }

        balanceRefresh.request()
    }

    private suspend fun notifyIncoming(notice: WalletNotice) {
        val sync = db.getWalletSyncDao()
        val proposed = ShownNotification(notice.key, notice.transfer, pendingDeliveryId = UUID.randomUUID().toString())

        // Сохраняем маршрут до показа. Если процесс остановится до подтверждения доставки,
        // повторный notify с тем же тегом обновит существующее системное уведомление.
        val deliveryId = if (sync.claim(proposed) != -1L) {
            proposed.pendingDeliveryId
        } else {
            sync.shownNotification(notice.key)?.pendingDeliveryId
        } ?: return

        val posted = NotificationUtils.showNotification(
            context, notice.title, notice.text, notice.kind, notice.key, deliveryId = deliveryId,
        )
        if (posted) {
            sync.acknowledgeNotification(notice.key)
        } else {
            sync.release(notice.key)
        }
    }

    private suspend fun stillOwned(push: IncomingPush): Boolean =
        db.getProfileDao().getSavedAppId() == push.appId &&
            recipientWallet(push.recipient, reserve = push.walletId == 0L) == push.walletId

    private suspend fun recipientWallet(address: String, reserve: Boolean): Long? {
        val walletProfiles = db.getWalletProfileDao()
        if (reserve) {
            if (EmergencyPrivacy.active(context) && !walletProfiles.hasAnyWalletProfile()) return null

            val summary = centralAddresses.observeSummary().first()
            return 0L.takeIf { summary?.address == address && summary.keyAvailable }
        }

        val walletId = db.getAddressDao().getAddressEntityByAddress(address)?.walletId ?: return null

        return walletId.takeIf { walletProfiles.getWalletNameById(it) != null }
    }

    private fun paymentsAllowed(reserve: Boolean): Boolean =
        !EmergencyPrivacy.active(context) && (reserve || preferences.getBoolean(PrefKeys.AUTO_CHECK_AML, true))

    private suspend fun defer(push: IncomingPush) {
        pushes.defer(push.id, System.currentTimeMillis() + RETRY_DELAY)
    }

    private fun IncomingPush.claim() =
        TransferClaim(txId, eventKey, sender, recipient, token, amount.toBigInteger(), blockTimestamp)

    private companion object {
        const val BATCH_SIZE = 20
        val RETRY_DELAY = 30.seconds.inWholeMilliseconds
        val RECEIPT_WAIT_LIMIT = 7.days.inWholeMilliseconds
    }
}
