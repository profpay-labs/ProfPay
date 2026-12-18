package com.profpay.wallet.notification

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.Intent
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.tron.impl.ConfirmedTransferVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.data.aml.service.AmlPaymentProcessor
import com.profpay.data.transfer.service.IncomingTransactionProcessor
import com.profpay.data.transfer.service.TransactionToken
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.R
import com.profpay.wallet.notification.NotificationUtils.showNotification
import io.sentry.Sentry
import javax.inject.Inject

/**
 * Координатор обработки push-событий.
 * Делегирует обработку соответствующим сервисам и репозиториям.
 */
class PushEventHandler @Inject constructor(
    private val db: AppDatabase,
    private val verifier: ConfirmedTransferVerifier,
    private val centralAddresses: CentralAddressLocalRepository,
    private val pendingAmlTransactionLocalRepository: PendingAmlTransactionLocalRepository,
    private val pendingTransactionLocalRepository: PendingTransactionLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val addressLocalRepository: AddressLocalRepository,
    private val smartContractLocalRepository: SmartContractLocalRepository,
    private val incomingTransactionProcessor: IncomingTransactionProcessor,
    private val amlPaymentProcessor: AmlPaymentProcessor,
) {

    suspend fun handle(context: Context, event: PushEvent, intent: Intent) {
        val notificationTitle = intent.getStringExtra("title") ?: "Уведомление"
        val notificationText = intent.getStringExtra("message") ?: "Сообщение"

        when (event) {
            is PushEvent.AmlPaymentSuccess -> {
                pendingAmlTransactionLocalRepository.markAsSuccessful(event.transactionId)
                notifyOnce(context, notificationTitle, notificationText, "aml-ok:" + event.transactionId)
            }

            is PushEvent.AmlPaymentError -> {
                pendingAmlTransactionLocalRepository.markAsError(event.transactionId)
                notifyOnce(context, notificationTitle, notificationText, "aml-error:" + event.transactionId)
            }

            is PushEvent.TransferError -> {
                // Подсказка из push не отменяет подтверждение сети и не удаляет заявку на сверку.
                if (db.getTransferAttemptDao().tracked(event.transactionId)) return
                if (db.getTransactionsDao().isTransactionSuccessful(event.transactionId)) return

                handleTransferError(event)
                notifyOnce(context, notificationTitle, notificationText, "transfer-error:" + event.transactionId)
            }

            is PushEvent.TransferSuccess -> {
                notifyOnce(context, notificationTitle, notificationText, "transfer-ok:" + event.txid)
            }

            is PushEvent.DeployContractSuccess -> {
                handleDeploy(event)
                notifyOnce(context, notificationTitle, notificationText, "contract:" + event.contractAddress)
            }

            is PushEvent.NewTransaction -> {
                if (event.targetAddress != event.to) return

                val central = event.type == RestTransactionType.CENTRAL
                if (central && (event.token != com.profpay.wallet.notification.TransactionToken.TRX ||
                        centralAddresses.get()?.address != event.to)) return
                if (!central && addressLocalRepository.getByAddress(event.to) == null) return

                val key = intent.getStringExtra("transferEventKey") ?: "legacy"
                val claim = TransferClaim(
                    event.txid, key, event.from, event.to, event.token.symbol,
                    event.amount.toBigIntegerOrNull() ?: return, event.blockTimestamp,
                )

                val verified = verifier.verifiedKey(claim) ?: return

                if (event.type == RestTransactionType.CENTRAL) {
                    handleCentralAddressTransaction(context, event, verified)
                } else {
                    handleNewTransaction(context, event, verified)
                }
            }
        }
    }

    private suspend fun notifyOnce(context: Context, title: String, text: String, notificationKey: String) {
        val sync = db.getWalletSyncDao()
        if (sync.claim(ShownNotification(notificationKey)) == -1L) return
        try {
            showNotification(context, title, text, notificationKey = notificationKey)
        } catch (e: RuntimeException) {
            sync.release(notificationKey)
            Sentry.captureException(e)
        }
    }

    private suspend fun handleTransferError(event: PushEvent.TransferError) {
        val address = addressLocalRepository.getByAddress(event.senderAddress)
        pendingTransactionLocalRepository.deleteByTxId(event.transactionId)
        transactionLocalRepository.deleteByTxId(event.transactionId)

        address?.id?.let {
            transactionLocalRepository.markAsUnprocessedByTxId(event.transactionId)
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
        context: Context,
        event: PushEvent.NewTransaction,
        key: String,
    ) {
        val amount = event.amount.toBigIntegerOrNull() ?: return
        notifyOnce(
            context,
            "💰 Пополнение центрального адреса",
            "Получено: " + amount.toTokenAmount() + " TRX\nОт " + event.from.take(6) + "…" + event.from.takeLast(4),
            notificationKey = event.txid + ":" + key,
        )
        incomingTransactionProcessor.processCentralAddressTransaction(
            txid = event.txid,
            from = event.from,
            to = event.to,
            amountStr = event.amount,
            tokenSymbol = event.token.symbol,
            blockTimestamp = event.blockTimestamp,
            eventKey = key,
        )
    }

    private suspend fun handleNewTransaction(context: Context, event: PushEvent.NewTransaction, key: String) {
        val targetAddress = addressLocalRepository.getByAddress(event.targetAddress) ?: return
        if (targetAddress.address != event.from && targetAddress.address != event.to) return

        val amount = event.amount.toBigIntegerOrNull() ?: return
        val isSender = targetAddress.address == event.from

        val title = if (isSender) {
            "\uD83D\uDCB8 Отправлено: ${amount.toTokenAmount()} ${event.token.symbol}"
        } else {
            "\uD83D\uDCB0 Получено: ${amount.toTokenAmount()} ${event.token.symbol}"
        }

        val counterparty = if (isSender) event.to else event.from
        val message = if (isSender) "На" else "От"

        // Уведомление о проверенном переводе не зависит от порядка синхронизации и запроса баланса.
        notifyOnce(
            context, title,
            message + " " + counterparty.take(6) + "..." + counterparty.takeLast(4),
            notificationKey = event.txid + ":" + key,
        )

        val sharedPrefs = context.getSharedPreferences(
            context.getString(R.string.preference_file_key),
            MODE_PRIVATE
        )
        val autoCheckAml = sharedPrefs.getBoolean(PrefKeys.AUTO_CHECK_AML, true)

        val tokenType = when (event.token) {
            com.profpay.wallet.notification.TransactionToken.TRX -> TransactionToken.TRX
            com.profpay.wallet.notification.TransactionToken.USDT -> TransactionToken.USDT
        }

        when (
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
        ) {
            is IncomingTransactionProcessor.ProcessResult.Sent -> Unit

            is IncomingTransactionProcessor.ProcessResult.Received -> {
                // Если нужна AML проверка — выполняем
                if (result.requiresAmlCheck) {
                    runCatching {
                        when (
                            val amlResult = amlPaymentProcessor.processAmlReport(
                                address = result.toAddress,
                                txid = result.txid,
                            )
                        ) {
                            is AmlPaymentProcessor.AmlProcessResult.Success -> { /* OK */ }
                            is AmlPaymentProcessor.AmlProcessResult.Error -> {
                                showNotification(
                                    context,
                                    "Ошибка авто. проверки AML",
                                    amlResult.message
                                )
                            }
                        }
                    }.onFailure { ex ->
                        Sentry.captureException(ex)
                    }
                }
            }

            is IncomingTransactionProcessor.ProcessResult.Skipped -> {
                // Повторный push не должен запускать автоматическую проверку заново.
            }
        }
    }
}
