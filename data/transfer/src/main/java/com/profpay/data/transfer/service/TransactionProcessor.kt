package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.crypto.util.toBase64
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.tron.Tron
import com.profpay.core.tron.model.BandwidthEstimate
import com.profpay.core.tron.model.EnergyEstimate
import com.profpay.core.tron.model.SignedTransactionData
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.config.exception.ConfigError
import com.profpay.domain.config.repository.ConfigRepository
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable.Reason
import com.profpay.domain.transfer.model.CreateTransferParams
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransactionData
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferCommissionData
import com.profpay.domain.transfer.model.TransferCosts
import com.profpay.domain.transfer.model.TransferToken
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.transfer.usecase.ValidateTransferUseCase
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.math.BigInteger
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.milliseconds

/**
 * Процессор транзакций — отвечает за создание, подписание и отправку транзакций.
 *
 * Координирует:
 * - Валидацию параметров перевода
 * - Подписание транзакции и транзакции комиссии
 * - Сохранение заявки в локальную БД до отправки на сервер
 */
@Singleton
internal class TransactionProcessor @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val profileLocalRepository: ProfileLocalRepository,
    private val recovery: TransferRecovery,
    private val transferRepository: TransferRepository,
    private val privateKeyProvider: PrivateKeyProvider,
    private val validateTransfer: ValidateTransferUseCase,
    private val tron: Tron,
    @param:IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val configRepository: ConfigRepository,
    private val network: NetworkMonitor,
) : WalletTransfers {

    private val inFlight = ConcurrentHashMap<String, String>()

    override fun isValidRecipientAddress(address: String): Boolean = tron.addressUtilities.isValidTronAddress(address)

    override suspend fun isAddressActivated(address: String): Boolean = transferIo {
        tron.addressUtilities.isAddressActivated(address)
    }

    override suspend fun checkRecipient(
        sender: WalletAddressLocal?,
        receiver: String,
        token: TokenType,
    ): RecipientStatus = transferIo {
        val contract = async { runInterruptible { tron.addressUtilities.isContractAddress(receiver) } }
        val activated = tron.addressUtilities.isAddressActivated(receiver)
        val activationFee = if (!activated && token == TokenType.TRX) accountCreationFee().toTokenAmount() else null
        val payer = sender?.let { commissionPayer(it, token.tokenName) }

        RecipientStatus(
            isContract = contract.await(),
            isActivated = activated,
            activationFee = activationFee,
            feePayer = payer,
        )
    }

    /**
     * Отправить транзакцию.
     * Повторный запрос с той же суммой и адресами проверяет ранее сохранённую заявку.
     */
    override suspend fun sendTransaction(
        sender: String,
        receiver: String,
        amount: BigInteger,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal?,
        commissionResult: EstimateCommissionResult,
        expectedReceived: BigInteger,
        sourceTransactionId: Long?,
        expectedPayer: String?,
        authorization: TransferAuthorization,
    ): TransferUiResult = withContext(dispatcher) {
        if (!authorization.isCurrent()) return@withContext TransferUiResult.Failure(TransferError.ConfirmationExpired)
        if (network.state.value.issue != null) return@withContext offlineFailure()

        if (tokenEntity == null) return@withContext TransferUiResult.Failure(TransferError.TokenNotFound)
        val tokenType = TokenType.fromName(tokenEntity.tokenName)
            ?: return@withContext TransferUiResult.Failure(TransferError.TokenNotFound)
        val key = "$sender:$receiver:${tokenEntity.tokenName}:$amount"
        val requestId = UUID.randomUUID().toString()
        inFlight.putIfAbsent(key, requestId)?.let { return@withContext TransferUiResult.Pending(it) }

        try {
            val senderEntity = addressLocalRepository.getByAddress(sender)
                ?: return@withContext TransferUiResult.Failure(TransferError.SenderAddressNotFound)
            if (senderEntity.walletId != authorization.walletId) throw TransferError.WalletUnavailable

            val owner = addressLocalRepository.getGeneralAddressByWalletId(senderEntity.walletId)
            requireAuthorization(authorization)
            recovery.previous(owner, sender, receiver, tokenEntity.tokenName, amount)?.let { return@withContext it }

            validateTransfer.validateAmounts(tokenType, amount.toTokenAmount(), commission.toTokenAmount()).getOrThrow()
            val prepared = withTimeoutOrNull(PREPARATION_TIMEOUT_MS.milliseconds) {
                val userId = profileLocalRepository.getUserId()
                prepareTransfer(
                    requestId, userId, senderEntity, receiver, amount, commission, tokenEntity,
                    tokenType, commissionResult, expectedReceived, expectedPayer, authorization,
                )
            } ?: return@withContext TransferUiResult.Failure(TransferError.PreparationTimedOut)

            // Пока шла оценка комиссии, связь могла пропасть. Начатый broadcast не прерываем.
            requireAuthorization(authorization)
            if (network.state.value.issue != null) return@withContext offlineFailure()
            executeTransfer(owner, amount, prepared, sourceTransactionId, authorization)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            TransferUiResult.Failure(classifyPreparationFailure(error))
        } finally {
            inFlight.remove(key, requestId)
        }
    }

    private fun classifyPreparationFailure(error: Exception): TransferError = when (error) {
        is SocketTimeoutException -> TransferError.PreparationTimedOut
        is TronUnavailableException -> TransferError.NetworkError(error)
        is TransferError -> error
        else -> {
            Log.w(TAG, "Transfer preparation failed: ${error.javaClass.simpleName}")
            TransferError.PreparationFailed
        }
    }

    private fun offlineFailure() = TransferUiResult.Failure(
        TransferError.NetworkError(IOException("Нет связи для отправки перевода")),
    )

    private fun requireAuthorization(authorization: TransferAuthorization) {
        if (!authorization.isCurrent()) throw TransferError.ConfirmationExpired
    }

    override suspend fun acknowledgeConfirmation(requestId: String) = recovery.acknowledge(requestId)

    private suspend fun prepareTransfer(
        requestId: String,
        userId: Long,
        senderEntity: WalletAddressLocal,
        receiver: String,
        amount: BigInteger,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal,
        tokenType: TokenType,
        commissionResult: EstimateCommissionResult,
        expectedReceived: BigInteger,
        expectedPayer: String?,
        authorization: TransferAuthorization,
    ): PreparedTransfer {
        val sender = senderEntity.address
        val tokenName = tokenEntity.tokenName
        val token = if (tokenType == TokenType.TRX) TransferToken.TRX else TransferToken.USDT_TRC20

        requireAuthorization(authorization)
        val privateKey = privateKeyProvider.resolve(senderEntity)

        try {
            val payer = getCommissionAddressInfo(privateKey, tokenName, senderEntity)
            try {
                if (expectedPayer != null && payer.address != expectedPayer) {
                    throw TransferError.ValidationError("commission", "Плательщик комиссии изменился. Проверьте перевод заново.")
                }

                val activationFee = if (tokenType == TokenType.TRX) activationFee(receiver) else BigInteger.ZERO
                val costs = TransferCosts(
                    token = tokenType,
                    amount = amount.toTokenAmount(),
                    commission = commission.toTokenAmount(),
                    activationFee = activationFee.toTokenAmount(),
                )
                val actualAmount = costs.receivedAmount.toSunAmount()
                if (actualAmount != expectedReceived) {
                    throw TransferError.ValidationError("amount", "Расходы изменились. Проверьте сумму заново.")
                }

                validateTransfer.validate(
                    ValidateTransferUseCase.Params(
                        senderAddress = sender,
                        commissionAddress = payer.address,
                        tokenType = tokenType,
                        tokenBalance = tokenEntity.availableBalance.toTokenAmount(),
                        amount = costs.amount,
                        commission = costs.commission,
                        activationFee = costs.activationFee,
                    ),
                ).getOrThrow()
                val feeAddress = requireFeeAddress()

                requireAuthorization(authorization)
                val (signed, energy, bandwidth) = signTransaction(token, sender, receiver, privateKey, actualAmount)

                requireAuthorization(authorization)
                val signedCommission = signCommissionTransaction(payer, feeAddress, commission)

                val mainBandwidth = bandwidthToPurchase(sender, bandwidth.bandwidth)
                val feeBandwidth = bandwidthToPurchase(payer.address, signedCommission.bandwidthEstimate.bandwidth)
                val params = CreateTransferParams(
                    userId = userId,
                    requestId = requestId,
                    txId = signed.txid,
                    token = token,
                    transactionData = TransactionData(
                        address = sender,
                        receiverAddress = receiver,
                        amount = actualAmount.toString(),
                        bandwidthRequired = mainBandwidth,
                        estimateEnergy = energy.energy,
                        txnBytes = checkNotNull(signed.signedTxn).toBase64(),
                    ),
                    commissionData = TransferCommissionData(
                        address = payer.address,
                        amount = commission.toString(),
                        bandwidthRequired = feeBandwidth,
                        categories = commissionResult.categories,
                        txnBytes = checkNotNull(signedCommission.signedTransaction.signedTxn).toBase64(),
                    ),
                )
                val expiresAt = maxOf(signed.expiresAtMillis, signedCommission.signedTransaction.expiresAtMillis)
                val payerBalance = runInterruptible(dispatcher) { tron.addressUtilities.getTrxBalance(payer.address) }

                return PreparedTransfer(params, expiresAt, payerBalance)
            } finally {
                if (payer.privateKey !== privateKey) payer.privateKey.fill(0)
            }
        } finally {
            privateKey.fill(0)
        }
    }

    private suspend fun bandwidthToPurchase(address: String, estimate: Long): Long =
        runInterruptible(dispatcher) {
            if (tron.accounts.hasEnoughBandwidth(address, estimate)) 0L else estimate
        }

    override suspend fun commissionPayer(sender: WalletAddressLocal, tokenName: String): String {
        if (tokenName == TokenType.TRX.tokenName || sender.isGeneralAddress) return sender.address

        return centralAddressLocalRepository.get()?.address ?: throw TransferError.FeeAddressUnavailable
    }

    private suspend fun getCommissionAddressInfo(
        privateKey: ByteArray,
        tokenName: String,
        addressEntity: WalletAddressLocal,
    ): CommissionAddressInfo {
        if (tokenName == TokenType.TRX.tokenName || addressEntity.isGeneralAddress) {
            return CommissionAddressInfo(addressEntity.address, privateKey)
        }

        val centralAddress = centralAddressLocalRepository.get() ?: throw TransferError.FeeAddressUnavailable

        return CommissionAddressInfo(centralAddress.address, ByteUtils.parseHex(centralAddress.privateKey))
    }

    override suspend fun estimateCommission(
        sender: WalletAddressLocal,
        receiver: String,
        tokenName: String,
        amount: BigInteger,
    ): EstimateCommissionResult = transferIo {
        val token = TokenType.fromName(tokenName) ?: throw TransferError.TokenNotFound
        validateTransfer.validateAmounts(token, amount.toTokenAmount()).getOrThrow()

        val privateKey = privateKeyProvider.resolve(sender)

        try {
            val payer = getCommissionAddressInfo(privateKey, tokenName, sender)
            try {
                val feeAddress = requireFeeAddress()
                val (energy, bandwidth) = runInterruptible(dispatcher) {
                    val mainBytes = if (token == TokenType.TRX) {
                        tron.transactions.estimateBandwidthTrx(sender.address, receiver, privateKey, amount).bandwidth
                    } else {
                        tron.transactions.estimateBandwidth(sender.address, receiver, privateKey, amount).bandwidth
                    }
                    val energy = if (token == TokenType.TRX) 0L else {
                        tron.transactions.estimateEnergy(sender.address, receiver, privateKey, amount).energy
                    }

                    // Размер суммы комиссии в protobuf ещё неизвестен. Берём верхнюю границу для int64.
                    val feeBytes = tron.transactions.estimateBandwidthTrx(
                        payer.address, feeAddress, payer.privateKey, BigInteger.valueOf(Long.MAX_VALUE),
                    ).bandwidth
                    val bandwidth = chargeableBandwidth(sender.address, payer.address, mainBytes, feeBytes)

                    energy to bandwidth
                }

                transferRepository.estimateCommission(
                    EstimateCommissionParams(profileLocalRepository.getUserId(), sender.address, energy, bandwidth),
                ).getOrThrow()
            } finally {
                if (payer.privateKey !== privateKey) payer.privateKey.fill(0)
            }
        } finally {
            privateKey.fill(0)
        }
    }

    private fun chargeableBandwidth(sender: String, payer: String, mainBytes: Long, feeBytes: Long): Long {
        if (payer == sender) return chargeableBandwidth(sender, mainBytes + feeBytes)

        return chargeableBandwidth(sender, mainBytes) + chargeableBandwidth(payer, feeBytes)
    }

    private fun chargeableBandwidth(address: String, bytes: Long): Long =
        if (tron.accounts.hasEnoughBandwidth(address, bytes)) 0L else bytes

    override suspend fun activationFee(receiver: String): BigInteger = transferIo {
        if (tron.addressUtilities.isAddressActivated(receiver)) BigInteger.ZERO else accountCreationFee()
    }

    private suspend fun accountCreationFee(): BigInteger =
        runInterruptible { tron.addressUtilities.getCreateNewAccountFeeInSystemContract() }

    private suspend fun <T> transferIo(block: suspend CoroutineScope.() -> T): T = try {
        withContext(dispatcher, block)
    } catch (error: TronUnavailableException) {
        throw TransferError.NetworkError(error)
    }

    private suspend fun requireFeeAddress(): String {
        val configuration = configRepository.getFeeConfiguration().getOrElse { failure ->
            val apiError = (failure as? ConfigError)?.cause ?: failure
            val cause = (apiError as? NetworkError.UnknownError)?.cause ?: apiError
            if (cause is CancellationException) throw cause

            val reason = when (cause) {
                is IOException, is NetworkError.ConnectionError, is NetworkError.TimeoutError -> Reason.CONNECTION
                else -> Reason.UNAVAILABLE
            }
            throw FeeConfigurationUnavailable(reason, failure)
        }

        if (configuration.trxFeeAddress.isBlank()) throw FeeConfigurationUnavailable(Reason.MISSING)

        return configuration.trxFeeAddress
    }

    private suspend fun signTransaction(
        token: TransferToken,
        sender: String,
        receiver: String,
        privateKey: ByteArray,
        amount: BigInteger,
    ): Triple<SignedTransactionData, EnergyEstimate, BandwidthEstimate> =
        runInterruptible(dispatcher) {
            var energy = EnergyEstimate(0, BigInteger.ZERO)
            var bandwidth: BandwidthEstimate

            val signedTransaction = when (token) {
                TransferToken.USDT_TRC20 -> {
                    energy = tron.transactions.estimateEnergy(sender, receiver, privateKey, amount)
                    bandwidth = tron.transactions.estimateBandwidth(sender, receiver, privateKey, amount)
                    tron.transactions.getSignedUsdtTransaction(sender, receiver, privateKey, amount)
                }
                TransferToken.TRX -> {
                    bandwidth = tron.transactions.estimateBandwidthTrx(sender, receiver, privateKey, amount)
                    tron.transactions.getSignedTrxTransaction(sender, receiver, privateKey, amount)
                }
            }

            Triple(signedTransaction, energy, bandwidth)
        }

    private suspend fun signCommissionTransaction(
        commissionAddressInfo: CommissionAddressInfo,
        feeAddress: String,
        commission: BigInteger,
    ): SignedCommissionTransaction = runInterruptible(dispatcher) {
        val signedTransaction = tron.transactions.getSignedTrxTransaction(
            fromAddress = commissionAddressInfo.address,
            toAddress = feeAddress,
            privateKey = commissionAddressInfo.privateKey,
            amount = commission,
        )

        val bandwidthEstimate = tron.transactions.estimateBandwidthTrx(
            fromAddress = commissionAddressInfo.address,
            toAddress = feeAddress,
            privateKey = commissionAddressInfo.privateKey,
            amount = commission,
        )

        SignedCommissionTransaction(signedTransaction, bandwidthEstimate)
    }

    private suspend fun executeTransfer(
        owner: String,
        requestedAmount: BigInteger,
        prepared: PreparedTransfer,
        sourceTransactionId: Long?,
        authorization: TransferAuthorization,
    ): TransferUiResult {
        val params = prepared.params
        val transfer = params.transactionData
        val attempt = TransferAttempt(
            requestId = params.requestId,
            owner = owner,
            sender = transfer.address,
            recipient = transfer.receiverAddress,
            token = if (params.token == TransferToken.TRX) "TRX" else "USDT",
            amount = requestedAmount.toString(),
            txId = params.txId,
            expiresAt = prepared.expiresAt,
            sourceTransactionId = sourceTransactionId,
            commissionPayer = params.commissionData.address,
            reservedCommission = params.commissionData.amount.takeIf { params.token != TransferToken.TRX },
        )

        val commission = params.commissionData.amount.toBigInteger()
        val savedLocally = recovery.begin(
            attempt, transfer.amount.toBigInteger(), commission, prepared.payerBalance, authorization.isCurrent,
        )
        if (!savedLocally) {
            return recovery.previous(owner, attempt.sender, attempt.recipient, attempt.token, requestedAmount)
                ?: TransferUiResult.Failure(TransferError.PreparationFailed)
        }

        var saved = attempt
        return try {
            if (!authorization.isCurrent()) return discardUnsubmitted(attempt, authorization.walletId)

            val response = transferRepository.createTransfer(params, owner, authorization.isCurrent)
            if (response.exceptionOrNull() == TransferError.ConfirmationExpired) {
                return discardUnsubmitted(attempt, authorization.walletId)
            }

            response.onSuccess { saved = recovery.accepted(attempt, it.requestId) }

            val rejected = when (val error = response.exceptionOrNull()) {
                is CancellationException -> throw error
                is ApiException -> error.httpCode in REJECTED_HTTP_CODES || error.errorCode in REJECTED_TRANSFER_CODES
                is NetworkError.HttpError -> error.code in REJECTED_HTTP_CODES
                is TransferError.ValidationError, is TransferError.InsufficientFunds -> true
                else -> false
            }
            val result = recovery.awaitStatus(saved, rejected)
            val error = response.exceptionOrNull() as? ApiException
            if (result is TransferUiResult.Failure) {
                val message = when (error?.errorCode) {
                    "TRANSFER_FEE_TOO_LOW" -> "Комиссия изменилась. Рассчитайте перевод заново."
                    "TRANSFER_BALANCE_LOCKED" -> "У отправителя или плательщика комиссии есть незавершённый платёж."
                    "TRANSFER_CREDIT_LIMIT", "TRANSFER_CREDIT_COOLDOWN" -> "Покупка ресурсов временно недоступна."
                    else -> null
                }
                if (message != null) {
                    return TransferUiResult.Failure(TransferError.ValidationError("transfer", message))
                }
            }

            result
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // После начала POST результат может быть неизвестен. Повторяем только чтение статуса.
            Log.w(TAG, "Transfer status unavailable: ${error.javaClass.simpleName}")
            TransferUiResult.Pending(saved.requestId)
        }
    }

    private suspend fun discardUnsubmitted(attempt: TransferAttempt, walletId: Long): TransferUiResult =
        withContext(NonCancellable) {
            if (recovery.discardUnsubmitted(attempt, walletId)) {
                TransferUiResult.Failure(TransferError.ConfirmationExpired)
            } else {
                TransferUiResult.Pending(attempt.requestId)
            }
        }

    private data class PreparedTransfer(
        val params: CreateTransferParams,
        val expiresAt: Long,
        val payerBalance: BigInteger,
    )

    /**
     * Информация об адресе для оплаты комиссии.
     */
    data class CommissionAddressInfo(
        val address: String,
        val privateKey: ByteArray,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as CommissionAddressInfo
            return address == other.address && privateKey.contentEquals(other.privateKey)
        }

        override fun hashCode(): Int = 31 * address.hashCode() + privateKey.contentHashCode()
    }

    private data class SignedCommissionTransaction(
        val signedTransaction: SignedTransactionData,
        val bandwidthEstimate: BandwidthEstimate,
    )

    private companion object {
        const val TAG = "TransactionProcessor"
        const val PREPARATION_TIMEOUT_MS = 45_000L
        val REJECTED_HTTP_CODES = setOf(400, 401, 402, 403, 422)
        val REJECTED_TRANSFER_CODES = setOf("TRANSFER_BALANCE_LOCKED", "TRANSFER_CREDIT_LIMIT", "TRANSFER_CREDIT_COOLDOWN")
    }
}
