package com.profpay.wallet.notification

import android.content.Context
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.data.transfer.service.IncomingPushQueue
import com.profpay.data.transfer.service.IncomingTransferPush
import com.profpay.data.transfer.service.TransferPushFailure
import com.profpay.domain.contract.operation.RecordContractDeployment
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.notification.NotificationUtils.showNotification
import com.profpay.wallet.workers.IncomingPushScheduler
import io.sentry.Sentry
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class PushEventHandler @Inject constructor(
    private val walletProfiles: WalletProfileLocalRepository,
    private val transferFailure: TransferPushFailure,
    private val recordDeployment: RecordContractDeployment,
    private val incomingPush: IncomingPushQueue,
    private val incomingPushScheduler: IncomingPushScheduler,
    private val delivery: NotificationDelivery,
) {

    suspend fun handle(context: Context, event: PushEvent) {
        // После экстренного удаления история остаётся, но основной кошелёк уже недоступен.
        val privateMode = EmergencyPrivacy.active(context)
        if (privateMode && !walletProfiles.hasAny()) return

        when (event) {
            is PushEvent.WalletLogin -> notifyOnce(
                context,
                WalletNotice(
                    "login:${event.id}",
                    "Новый вход в кошелёк",
                    "Кошелёк открыли на другом устройстве. Проверьте, вы ли это.",
                    NoticeKind.Security,
                ),
            )

            is PushEvent.AmlPaymentSuccess -> notifyOnce(context, event.notice())

            is PushEvent.AmlPaymentError -> notifyOnce(context, event.notice())

            is PushEvent.TransferError -> {
                if (transferFailure.record(event.transactionId)) notifyOnce(context, event.notice())
            }

            is PushEvent.TransferSuccess -> notifyOnce(context, event.notice())

            is PushEvent.DeployContractSuccess -> {
                recordDeployment(event.contractAddress, event.address)
                notifyOnce(context, event.notice())
            }

            is PushEvent.DeployContractError -> notifyOnce(
                context,
                WalletNotice(
                    "contract-error:" + (event.notificationId ?: UUID.randomUUID()),
                    "Контракт не создан",
                    "Проверьте статус контракта и доступный баланс TRX.",
                    NoticeKind.Attention,
                ),
            )

            is PushEvent.DealUpdate -> notifyOnce(context, event.notice())

            is PushEvent.OperationError -> notifyOnce(context, event.notice())

            is PushEvent.NewTransaction -> {
                if (incomingPush.enqueue(event.toIncomingTransferPush())) incomingPushScheduler.request()
            }
        }
    }

    private suspend fun notifyOnce(context: Context, notice: WalletNotice) {
        delivery.postOnce(notice.key, notice.transfer) { id ->
            try {
                showNotification(context, notice.title, notice.text, notice.kind, notice.key, deliveryId = id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: RuntimeException) {
                Sentry.captureMessage("Notification delivery failed (${error.javaClass.simpleName})")
                false
            }
        }
    }
}

internal fun PushEvent.NewTransaction.toIncomingTransferPush() = IncomingTransferPush(
    txId = txid,
    targetAddress = targetAddress,
    from = from,
    to = to,
    amount = amount,
    token = token.symbol,
    systemTrx = type == RestTransactionType.CENTRAL,
    blockTimestamp = blockTimestamp,
    eventKey = eventKey,
)
