package com.profpay.data.transfer.service

import androidx.room.withTransaction
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.PendingTransactionEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferRequestStatus
import com.profpay.domain.transfer.model.TransferRequestStatus.State
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import java.math.BigInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

internal fun TransferAttempt.resolve(response: TransferRequestStatus): TransferOutcome {
    if (response.requestId != requestId) return TransferOutcome.PENDING
    if (response.txId != null && response.txId != txId) return TransferOutcome.PENDING

    // Часы телефона могут спешить. Ждём истечения обеих подписей по времени сервера.
    if (response.state == State.NOT_FOUND) {
        val checkedAt = response.checkedAtMs ?: return TransferOutcome.PENDING
        val expired = expiresAt > 0 && checkedAt - expiresAt > 60_000
        return if (!accepted && expired) TransferOutcome.FAILED else TransferOutcome.PENDING
    }
    if (response.txId != txId) return TransferOutcome.PENDING

    return when (response.state) {
        State.CONFIRMED -> TransferOutcome.CONFIRMED
        State.FAILED -> TransferOutcome.FAILED
        State.PARTIAL -> when {
            response.mainStatus == "CONFIRMED" && response.commissionStatus == "FAILED" -> TransferOutcome.ONLY_MAIN
            response.mainStatus == "FAILED" && response.commissionStatus == "CONFIRMED" -> TransferOutcome.ONLY_COMMISSION
            else -> TransferOutcome.PENDING
        }
        State.PROCESSING, State.BROADCASTED, State.NOT_FOUND -> TransferOutcome.PENDING
    }
}

internal class TransferRecovery @Inject constructor(
    private val db: AppDatabase,
    private val repository: TransferRepository,
    private val requests: TransferRequestStore,
    private val auth: WalletAuthProvider,
) {
    private val attempts get() = db.getTransferAttemptDao()

    suspend fun previous(
        owner: String,
        sender: String,
        receiver: String,
        token: String,
        amount: BigInteger,
    ): TransferUiResult? {
        if (owner != auth.getWalletAddress()) return TransferUiResult.Failure(TransferError.WalletUnavailable)

        requests.migrate(owner)
        val attempt = attempts.find(owner, sender, receiver, token, amount.toString())
        val outcome = attempt?.let { it.outcome?.let(TransferOutcome::valueOf) ?: checkStatus(it) }

        if (owner != auth.getWalletAddress()) return TransferUiResult.Failure(TransferError.WalletUnavailable)
        if (attempt == null) return null

        // Повторное нажатие только показывает итог. Запись снимается после показа сообщения.
        return if (outcome == null || outcome == TransferOutcome.PENDING) {
            TransferUiResult.Pending(attempt.requestId)
        } else {
            TransferUiResult.Previous(attempt.requestId, outcome)
        }
    }

    suspend fun acknowledge(requestId: String) = attempts.dismiss(requestId)

    suspend fun reconcile(owner: String): Boolean {
        if (owner != auth.getWalletAddress()) return false
        requests.migrate(owner)

        var available = true
        for (attempt in attempts.pending(owner)) {
            if (owner != auth.getWalletAddress()) return false
            if (checkStatus(attempt) == null) available = false
        }
        return available
    }

    suspend fun begin(
        attempt: TransferAttempt,
        amount: BigInteger,
        commission: BigInteger,
        commissionBalance: BigInteger? = null,
        isAuthorized: () -> Boolean = { true },
    ): Boolean = db.withTransaction {
        requireAuthorization(attempt.owner, isAuthorized)
        val addresses = db.getAddressDao()
        val sender = checkNotNull(addresses.getAddressEntityByAddress(attempt.sender))
        if (addresses.getGeneralAddressByWalletId(sender.walletId) != attempt.owner) {
            throw TransferError.WalletUnavailable
        }

        if (attempts.find(attempt.owner, attempt.sender, attempt.recipient, attempt.token, attempt.amount) != null) {
            return@withTransaction false
        }

        val receiver = addresses.getAddressEntityByAddress(attempt.recipient)
        val tokens = db.getTokenDao()
        val tokenId = tokens.getTokenIdByAddressIdAndTokenName(checkNotNull(sender.addressId), attempt.token)
        if (!canClaimReceipt(attempt, sender.walletId)) return@withTransaction false

        val debit = attempt.amount.toBigInteger()
        val remaining = (tokens.balance(tokenId) ?: throw TransferError.TokenNotFound) -
            tokens.reservedAmounts(tokenId).sumOf { it }
        if (remaining < debit) {
            throw TransferError.AmountExceedsBalance(
                debit.toTokenAmount().toPlainString(),
                remaining.toTokenAmount().toPlainString(),
            )
        }

        val requiredTrx = if (attempt.token == "TRX") debit else commission
        checkCommissionBalance(attempt.commissionPayer, commissionBalance, requiredTrx)

        if (attempts.claim(attempt) == -1L) return@withTransaction false

        val pending = PendingTransactionEntity(tokenId = tokenId, txid = attempt.txId, amount = debit)
        check(db.getPendingTransactionDao().insert(pending) != -1L)

        val row = TransactionEntity(
            txId = attempt.txId, walletId = sender.walletId, tokenName = attempt.token,
            senderAddressId = sender.addressId, receiverAddressId = receiver?.addressId,
            senderAddress = attempt.sender, receiverAddress = attempt.recipient,
            amount = amount, commission = commission, timestamp = pending.timestamp,
            type = if (receiver == null) TransactionType.SEND.code else TransactionType.BETWEEN_YOURSELF.code,
            status = "Pending", statusCode = TransactionStatusCode.PENDING.code,
        )
        check(db.getTransactionsDao().insertIfMissing(row))
        requireAuthorization(attempt.owner, isAuthorized)

        true
    }

    private fun requireAuthorization(owner: String, isAuthorized: () -> Boolean) {
        if (!isAuthorized()) throw TransferError.ConfirmationExpired
        if (owner != auth.getWalletAddress()) throw TransferError.WalletUnavailable
    }

    private suspend fun canClaimReceipt(attempt: TransferAttempt, walletId: Long): Boolean {
        val id = attempt.sourceTransactionId ?: return true
        val source = db.getTransactionsDao().transactionForReceipt(id)
        if (source == null || source.isProcessed || source.walletId != walletId ||
            source.receiverAddress != attempt.sender || source.tokenName != attempt.token ||
            source.amount.toString() != attempt.amount || source.statusCode != TransactionStatusCode.SUCCESS.code
        ) {
            throw TransferError.ValidationError("receipt", "Поступление уже обработано или недоступно")
        }

        return !attempts.hasPendingReceipt(id)
    }

    private suspend fun checkCommissionBalance(payer: String?, balance: BigInteger?, required: BigInteger) {
        if (payer == null || balance == null) return

        val reserved = attempts.reservedCommissions(payer).sumOf { it.toBigInteger() }
        val tokens = db.getTokenDao()
        val payerToken = db.getAddressDao().getAddressEntityByAddress(payer)?.addressId?.let {
            tokens.findTokenId(it, "TRX")
        }
        val heldTrx = payerToken?.let { tokens.reservedAmounts(it).sumOf { value -> value } } ?: BigInteger.ZERO
        val activation = db.getAddressActivationDao().find(payer)?.cost?.toBigInteger() ?: BigInteger.ZERO
        val available = (balance - reserved - heldTrx - activation).max(BigInteger.ZERO)
        if (available < required) {
            throw TransferError.InsufficientFeeBalance(
                payer,
                required.toTokenAmount().toPlainString(),
                available.toTokenAmount().toPlainString(),
            )
        }
    }

    // Используем только при подтверждённом отказе клиента до отправки HTTP-запроса.
    suspend fun discardUnsubmitted(attempt: TransferAttempt, walletId: Long): Boolean = db.withTransaction {
        val saved = attempts.byId(attempt.requestId) ?: return@withTransaction false
        if (saved.accepted || saved.outcome != null) return@withTransaction false

        if (db.getTransactionsDao().deleteUnsubmittedTransfer(saved.txId, walletId) != 1) return@withTransaction false

        db.getPendingTransactionDao().deletePendingTransactionByTxId(saved.txId)
        check(attempts.deleteUnsubmitted(saved.requestId) == 1)

        true
    }

    suspend fun accepted(attempt: TransferAttempt, responseId: String?): TransferAttempt {
        val canonicalId = responseId?.takeIf { it.isNotBlank() && it != attempt.requestId }
        attempts.rememberAcceptance(attempt.requestId, canonicalId)

        return attempt.copy(accepted = true, canonicalId = canonicalId)
    }

    suspend fun awaitStatus(attempt: TransferAttempt, rejected: Boolean): TransferUiResult =
        withTimeoutOrNull(75_000L.milliseconds) {
            var result: TransferUiResult? = null
            while (result == null) {
                if (auth.getWalletAddress() != attempt.owner) return@withTimeoutOrNull TransferUiResult.Pending(attempt.requestId)

                result = when (checkStatus(attempt, rejected)) {
                    TransferOutcome.CONFIRMED -> TransferUiResult.Success(attempt.requestId)
                    TransferOutcome.FAILED -> {
                        attempts.dismiss(attempt.requestId)
                        TransferUiResult.Failure(TransferError.TransferRejected(attempt.requestId))
                    }
                    TransferOutcome.ONLY_MAIN -> TransferUiResult.Partial(attempt.requestId, transferConfirmed = true)
                    TransferOutcome.ONLY_COMMISSION -> TransferUiResult.Partial(attempt.requestId, transferConfirmed = false)
                    TransferOutcome.PENDING, null -> null
                }
                if (result == null) delay(4_000L.milliseconds)
            }
            result
        } ?: TransferUiResult.Pending(attempt.requestId)

    private suspend fun fetchStatus(requestId: String): TransferRequestStatus? =
        repository.getRequestStatus(requestId).getOrElse { error ->
            if (error is CancellationException) throw error
            null
        }

    private suspend fun checkStatus(attempt: TransferAttempt, rejected: Boolean = false): TransferOutcome? {
        val saved = attempts.byId(attempt.requestId) ?: return null
        saved.outcome?.let { return TransferOutcome.valueOf(it) }

        val status = readStatus(saved) ?: return null
        if (auth.getWalletAddress() != saved.owner) return null
        if (status.requestId != saved.requestId || (status.txId != null && status.txId != saved.txId)) return null

        return db.withTransaction {
            // Между запросом и ответом фоновая сверка могла уже завершить заявку.
            if (auth.getWalletAddress() != attempt.owner) return@withTransaction null
            val current = attempts.byId(attempt.requestId) ?: return@withTransaction null
            current.outcome?.let { return@withTransaction TransferOutcome.valueOf(it) }

            val result = if (rejected && !current.accepted && status.state == State.NOT_FOUND) {
                TransferOutcome.FAILED
            } else {
                current.resolve(status)
            }

            if (result != TransferOutcome.PENDING) {
                finish(current, result)
            } else if (!current.accepted && status.txId == current.txId && status.state != State.NOT_FOUND) {
                attempts.accepted(current.requestId)
            }

            result
        }
    }

    private suspend fun readStatus(attempt: TransferAttempt): TransferRequestStatus? {
        val canonicalId = attempt.canonicalId
        if (canonicalId != null) {
            val status = fetchStatus(canonicalId)
            if (status != null && status.requestId == canonicalId && status.txId == attempt.txId) {
                return status.copy(requestId = attempt.requestId)
            }
        }

        return fetchStatus(attempt.requestId)
    }

    private suspend fun finish(attempt: TransferAttempt, result: TransferOutcome) {
        if (attempts.finish(attempt.requestId, result.name) == 0) return

        val sent = result == TransferOutcome.CONFIRMED || result == TransferOutcome.ONLY_MAIN
        if (sent) attempt.sourceTransactionId?.let { db.getTransactionsDao().transactionSetProcessedUpdateTrueById(it) }

        val code = if (sent) TransactionStatusCode.SUCCESS else TransactionStatusCode.FAILED
        if (result == TransferOutcome.ONLY_MAIN || result == TransferOutcome.ONLY_COMMISSION) {
            attempts.recordPartial(attempt.requestId, code.code, result.name)
        } else {
            attempts.finishPending(attempt.txId, code.code, if (sent) "Success" else "Failed")
        }
        db.getPendingTransactionDao().deletePendingTransactionByTxId(attempt.txId)

        val sync = db.getWalletSyncDao()
        val targets = buildList {
            add(BalanceRefresh(attempt.owner, attempt.sender, attempt.token))
            add(BalanceRefresh(attempt.owner, attempt.sender, "TRX"))
            sync.central()?.let { add(BalanceRefresh(attempt.owner, it, "TRX")) }
        }
        sync.enqueue(targets.distinct())
    }
}
