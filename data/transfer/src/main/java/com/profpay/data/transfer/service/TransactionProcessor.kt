package com.profpay.data.transfer.service

import android.util.Log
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
import com.profpay.domain.config.repository.ConfigRepository
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.CreateTransferParams
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransactionData
import com.profpay.domain.transfer.model.TransferCommissionData
import com.profpay.domain.transfer.model.TransferToken
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.transfer.usecase.ValidateTransferUseCase
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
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

/**
 * Процессор транзакций — отвечает за создание, подписание и отправку транзакций.
 *
 * Координирует:
 * - Валидацию параметров перевода
 * - Подписание транзакции и транзакции комиссии
 * - Сохранение заявки в локальную БД до отправки на сервер
 */
@Singleton
class TransactionProcessor @Inject internal constructor(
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
) {

    private val inFlight = ConcurrentHashMap<String, String>()

    /**
     * Отправить транзакцию.
     * Повторный запрос с той же суммой и адресами проверяет ранее сохранённую заявку.
     */
    suspend fun sendTransaction(
        sender: String,
        receiver: String,
        amount: BigInteger,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal?,
        commissionResult: EstimateCommissionResult,
    ): TransferUiResult = withContext(dispatcher) {
        if (network.state.value.issue != null) return@withContext offlineFailure()

        if (tokenEntity == null) return@withContext TransferUiResult.Failure(TransferError.TokenNotFound)
        val key = "$sender:$receiver:${tokenEntity.tokenName}:$amount"
        val requestId = UUID.randomUUID().toString()
        inFlight.putIfAbsent(key, requestId)?.let { return@withContext TransferUiResult.Pending(it) }

        try {
            val senderEntity = addressLocalRepository.getByAddress(sender)
                ?: return@withContext TransferUiResult.Failure(TransferError.SenderAddressNotFound)
            val owner = addressLocalRepository.getGeneralAddressByWalletId(senderEntity.walletId)
            recovery.previous(owner, sender, receiver, tokenEntity.tokenName, amount)?.let { return@withContext it }

            val prepared = withTimeoutOrNull(PREPARATION_TIMEOUT_MS) {
                val userId = profileLocalRepository.getUserId()
                prepareTransfer(requestId, userId, senderEntity, receiver, amount, commission, tokenEntity, commissionResult)
            } ?: return@withContext TransferUiResult.Failure(TransferError.PreparationTimedOut)

            // Пока шла оценка комиссии, связь могла пропасть. Начатый broadcast не прерываем.
            if (network.state.value.issue != null) return@withContext offlineFailure()
            executeTransfer(owner, amount, prepared)
        } catch (error: CancellationException) {
            throw error
        } catch (_: SocketTimeoutException) {
            TransferUiResult.Failure(TransferError.PreparationTimedOut)
        } catch (error: TronUnavailableException) {
            TransferUiResult.Failure(TransferError.NetworkError(error))
        } catch (error: TransferError) {
            TransferUiResult.Failure(error)
        } catch (error: Exception) {
            Log.w(TAG, "Transfer preparation failed: ${error.javaClass.simpleName}")
            TransferUiResult.Failure(TransferError.PreparationFailed)
        } finally {
            inFlight.remove(key, requestId)
        }
    }

    private fun offlineFailure() = TransferUiResult.Failure(
        TransferError.NetworkError(IOException("Нет связи для отправки перевода")),
    )

    suspend fun acknowledgeConfirmation(requestId: String) = recovery.acknowledge(requestId)

    private suspend fun prepareTransfer(
        requestId: String,
        userId: Long,
        senderEntity: WalletAddressLocal,
        receiver: String,
        amount: BigInteger,
        commission: BigInteger,
        tokenEntity: TokenBalanceLocal,
        commissionResult: EstimateCommissionResult,
    ): PreparedTransfer {
        val sender = senderEntity.address
        val tokenName = tokenEntity.tokenName
        val isTrx = tokenName == TokenType.TRX.tokenName
        val token = if (isTrx) TransferToken.TRX else TransferToken.USDT_TRC20
        val privateKey = privateKeyProvider.resolve(senderEntity)

        try {
            val payer = getCommissionAddressInfo(privateKey, tokenName, senderEntity)
            try {
                validateTransfer.validate(
                    ValidateTransferUseCase.Params(
                        senderAddress = sender,
                        commissionAddress = payer.address,
                        tokenType = TokenType.fromName(tokenName) ?: TokenType.USDT,
                        tokenBalance = tokenEntity.availableBalance.toTokenAmount(),
                        amount = amount.toTokenAmount(),
                        commission = commission.toTokenAmount(),
                    ),
                ).getOrThrow()
                val feeAddress = getFeeAddress() ?: throw TransferError.FeeAddressUnavailable
                val actualAmount = if (isTrx) calculateTrxAmount(receiver, amount, commission) else amount
                val (signed, energy, bandwidth) = signTransaction(token, sender, receiver, privateKey, actualAmount)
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
                return PreparedTransfer(params, maxOf(signed.expiresAtMillis, signedCommission.signedTransaction.expiresAtMillis))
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

    /**
     * Получить информацию об адресе для оплаты комиссии.
     */
    suspend fun getCommissionAddressInfo(
        privateKey: ByteArray,
        tokenName: String,
        addressEntity: WalletAddressLocal,
    ): CommissionAddressInfo {
        val isGeneralAddress = addressLocalRepository.isGeneralAddress(addressEntity.address)
        val centralAddress = centralAddressLocalRepository.get()
            ?: throw TransferError.FeeAddressUnavailable

        return if (tokenName == TokenType.TRX.tokenName || isGeneralAddress) {
            CommissionAddressInfo(
                address = addressEntity.address,
                privateKey = privateKey,
            )
        } else {
            CommissionAddressInfo(
                address = centralAddress.address,
                privateKey = ByteUtils.parseHex(centralAddress.privateKey),
            )
        }
    }

    private suspend fun calculateTrxAmount(
        receiver: String,
        amount: BigInteger,
        commission: BigInteger,
    ): BigInteger {
        val activationFee = if (tron.addressUtilities.isAddressActivated(receiver)) {
            BigInteger.ZERO
        } else {
            runInterruptible(dispatcher) { tron.addressUtilities.getCreateNewAccountFeeInSystemContract() }
        }
        return amount - commission - activationFee
    }

    private suspend fun getFeeAddress(): String? =
        configRepository.getFeeConfiguration().fold(
            onSuccess = { it.trxFeeAddress },
            onFailure = {
                // TODO: Добавить логирование
                null
            },
        )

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
        )

        // Для поиска повтора нужна введённая сумма, для истории и резерва — сумма после вычета комиссии.
        if (!recovery.begin(attempt, transfer.amount.toBigInteger(), params.commissionData.amount.toBigInteger())) {
            return recovery.previous(owner, attempt.sender, attempt.recipient, attempt.token, requestedAmount)
                ?: TransferUiResult.Failure(TransferError.PreparationFailed)
        }

        var saved = attempt
        return try {
            val response = transferRepository.createTransfer(params)
            response.onSuccess { saved = recovery.accepted(attempt, it.requestId) }

            val rejected = when (val error = response.exceptionOrNull()) {
                is CancellationException -> throw error
                is ApiException -> error.httpCode in REJECTED_HTTP_CODES
                is NetworkError.HttpError -> error.code in REJECTED_HTTP_CODES
                is TransferError.ValidationError, is TransferError.InsufficientFunds -> true
                else -> false
            }
            recovery.awaitStatus(saved, rejected)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // После начала POST результат может быть неизвестен. Повторяем только чтение статуса.
            Log.w(TAG, "Transfer status unavailable: ${error.javaClass.simpleName}")
            TransferUiResult.Pending(saved.requestId)
        }
    }

    private data class PreparedTransfer(val params: CreateTransferParams, val expiresAt: Long)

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
    }
}
