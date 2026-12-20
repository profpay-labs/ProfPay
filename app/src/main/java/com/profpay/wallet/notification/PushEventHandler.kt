package com.profpay.wallet.notification

import android.content.Context
import android.content.Context.MODE_PRIVATE
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.tron.impl.ConfirmedTransferVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.data.transfer.service.IncomingTransactionProcessor
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.R
import com.profpay.wallet.notification.NotificationUtils.showNotification
import com.profpay.wallet.security.EmergencyPrivacy
import io.sentry.Sentry
import kotlinx.coroutines.CancellationException
import java.util.UUID
import javax.inject.Inject
import com.profpay.data.transfer.service.TransactionToken as TransferToken

class PushEventHandler @Inject constructor(
    private val db: AppDatabase,
    private val verifier: ConfirmedTransferVerifier,
    private val centralAddresses: CentralAddressLocalRepository,
    private val pendingAmlTransactionLocalRepository: PendingAmlTransactionLocalRepository,
    private val pendingTransactionLocalRepository: PendingTransactionLocalRepository,
    private val addressLocalRepository: AddressLocalRepository,
    private val smartContractLocalRepository: SmartContractLocalRepository,
    private val incomingTransactionProcessor: IncomingTransactionProcessor,
    private val amlPaymentProcessor: PayAmlReport,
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

            is PushEvent.AmlPaymentError -> {
                pendingAmlTransactionLocalRepository.markAsError(event.transactionId)
                notifyOnce(context, event.notice())
            }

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

            is PushEvent.NewTransaction -> {
                if (event.targetAddress != event.to) return

                val central = event.type == RestTransactionType.CENTRAL
                if (central) {
                    if (event.token != TransactionToken.TRX || centralAddresses.get()?.address != event.to) return
                } else if (addressLocalRepository.getByAddress(event.to) == null) {
                    return
                }

                val claim = TransferClaim(
                    txId = event.txid,
                    eventKey = event.eventKey ?: "legacy",
                    sender = event.from,
                    recipient = event.to,
                    token = event.token.symbol,
                    amount = event.amount.toBigIntegerOrNull() ?: return,
                    timestamp = event.blockTimestamp,
                )

                val verified = verifier.verifiedKey(claim) ?: return

                notifyOnce(context, event.incomeNotice(verified))

                // Нейтральный push обновляет историю, но не разрешает платные действия.
                val allowPayments = !privateMode && !EmergencyPrivacy.active(context)
                if (central) {
                    handleCentralAddressTransaction(event, verified, allowPayments)
                } else {
                    handleNewTransaction(context, event, verified, allowPayments)
                }
            }
        }
    }

    private suspend fun notifyOnce(context: Context, notice: WalletNotice) {
        val sync = db.getWalletSyncDao()
        if (sync.claim(ShownNotification(notice.key)) == -1L) return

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

    private suspend fun handleCentralAddressTransaction(
        event: PushEvent.NewTransaction,
        key: String,
        allowPayments: Boolean,
    ) {
        incomingTransactionProcessor.processCentralAddressTransaction(
            txid = event.txid,
            from = event.from,
            to = event.to,
            amountStr = event.amount,
            tokenSymbol = event.token.symbol,
            blockTimestamp = event.blockTimestamp,
            eventKey = key,
            activateAddresses = allowPayments,
        )
    }

    private suspend fun handleNewTransaction(
        context: Context,
        event: PushEvent.NewTransaction,
        key: String,
        allowPayments: Boolean,
    ) {
        val sharedPrefs = context.getSharedPreferences(
            context.getString(R.string.preference_file_key),
            MODE_PRIVATE
        )
        val autoCheckAml = allowPayments && sharedPrefs.getBoolean(PrefKeys.AUTO_CHECK_AML, true)

        val tokenType = when (event.token) {
            TransactionToken.TRX -> TransferToken.TRX
            TransactionToken.USDT -> TransferToken.USDT
        }

        val result = incomingTransactionProcessor.processNewTransaction(
            txid = event.txid,
            targetAddress = event.targetAddress,
            from = event.from,
            to = event.to,
            amountStr = event.amount,
            tokenSymbol = event.token.symbol,
            tokenType = tokenType,
            blockTimestamp = event.blockTimestamp,
            eventKey = key,
            autoCheckAml = autoCheckAml,
        )

        if (!autoCheckAml || result !is IncomingTransactionProcessor.ProcessResult.Received || !result.requiresAmlCheck) return

        val report = try {
            amlPaymentProcessor.pay(result.toAddress, result.txid, event.token.symbol) {
                !EmergencyPrivacy.active(context) && sharedPrefs.getBoolean(PrefKeys.AUTO_CHECK_AML, true)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Sentry.captureException(error)
            null
        }

        if (report != AmlPaymentOutcome.Accepted && report != AmlPaymentOutcome.Pending) {
            notifyOnce(
                context,
                WalletNotice(
                    "aml-auto:" + event.txid,
                    "Автопроверка AML не завершена",
                    "Проверьте статус в деталях перевода, прежде чем оплачивать отчёт.",
                    NoticeKind.Attention,
                ),
            )
        }
    }
}
