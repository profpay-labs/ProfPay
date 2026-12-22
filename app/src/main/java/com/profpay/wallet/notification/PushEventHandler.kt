package com.profpay.wallet.notification

import android.content.Context
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.wallet.notification.NotificationUtils.showNotification
import com.profpay.wallet.security.EmergencyPrivacy
import io.sentry.Sentry
import kotlinx.coroutines.CancellationException
import java.util.UUID
import javax.inject.Inject

class PushEventHandler @Inject constructor(
    private val db: AppDatabase,
    private val pendingAmlTransactionLocalRepository: PendingAmlTransactionLocalRepository,
    private val pendingTransactionLocalRepository: PendingTransactionLocalRepository,
    private val smartContractLocalRepository: SmartContractLocalRepository,
    private val incomingPush: IncomingPushQueue,
) {

    suspend fun handle(context: Context, event: PushEvent) {
        // После экстренного удаления история остаётся, но основной кошелёк уже недоступен.
        val privateMode = EmergencyPrivacy.active(context)
        if (privateMode && !db.getWalletProfileDao().hasAnyWalletProfile()) return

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

            is PushEvent.AmlPaymentSuccess -> {
                pendingAmlTransactionLocalRepository.markAsSuccessful(event.transactionId)
                notifyOnce(context, event.notice())
            }

            is PushEvent.AmlPaymentError -> notifyOnce(context, event.notice())

            is PushEvent.TransferError -> {
                // Ошибка из push не должна стирать историю или отменять сверку с TRON.
                if (db.getTransferAttemptDao().tracked(event.transactionId)) return
                if (db.getTransactionsDao().isTransactionSuccessful(event.transactionId)) return

                db.getTransferAttemptDao().finishPending(event.transactionId, TransactionStatusCode.FAILED.code, "Failed")
                pendingTransactionLocalRepository.deleteByTxId(event.transactionId)

                notifyOnce(context, event.notice())
            }

            is PushEvent.TransferSuccess -> notifyOnce(context, event.notice())

            is PushEvent.DeployContractSuccess -> {
                handleDeploy(event)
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

            is PushEvent.NewTransaction -> incomingPush.enqueue(event)
        }
    }

    private suspend fun notifyOnce(context: Context, notice: WalletNotice) {
        val sync = db.getWalletSyncDao()
        if (sync.claim(ShownNotification(notice.key, notice.transfer)) == -1L) return

        try {
            val posted = showNotification(context, notice.title, notice.text, notice.kind, notice.key)
            if (!posted) sync.release(notice.key)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: RuntimeException) {
            sync.release(notice.key)
            Sentry.captureException(error)
        }
    }

    private suspend fun handleDeploy(event: PushEvent.DeployContractSuccess) {
        if (smartContractLocalRepository.get() == null) {
            smartContractLocalRepository.insert(
                SmartContractLocal(
                    contractAddress = event.contractAddress,
                    ownerAddress = event.address
                )
            )
        } else {
            smartContractLocalRepository.restore(event.contractAddress)
        }
    }
}
