package com.profpay.data.aml.service

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.crypto.util.toBase64
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.tron.Tron
import com.profpay.core.tron.model.SignedTransactionData
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.PaymentStatus
import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal
import com.profpay.domain.aml.repository.AmlRepository
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import java.math.BigInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AmlPaymentProcessor @Inject constructor(
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val pending: PendingAmlTransactionLocalRepository,
    private val tron: Tron,
    private val profiles: ProfileLocalRepository,
    private val reports: AmlRepository,
    private val submitPayment: ProcessAmlPaymentUseCase,
    private val network: NetworkMonitor,
    private val auth: WalletAuthProvider,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PayAmlReport {
    private val payments = Mutex()

    override suspend fun quote(authorization: AmlRequestAuthorization): AmlPaymentQuote? = withContext(ioDispatcher) {
        if (!authorization.isCurrent()) return@withContext null

        val payer = centralAddressLocalRepository.get() ?: return@withContext null
        reports.quoteAmlPayment(payer.address, authorization).getOrThrow()
    }

    override suspend fun pay(
        address: String,
        txId: String,
        tokenName: String?,
        confirmedQuote: AmlPaymentQuote?,
        automatic: Boolean,
        authorization: AmlRequestAuthorization,
        canSubmit: () -> Boolean,
    ): AmlPaymentOutcome = withContext(ioDispatcher) {
        payments.withLock {
            payLocked(address, txId, tokenName, confirmedQuote, automatic, authorization, canSubmit)
        }
    }

    private suspend fun payLocked(
        address: String,
        txId: String,
        tokenName: String?,
        confirmedQuote: AmlPaymentQuote?,
        automatic: Boolean,
        authorization: AmlRequestAuthorization,
        canSubmit: () -> Boolean,
    ): AmlPaymentOutcome {
        if (!canSubmit() || !authorization.isCurrent() || network.state.value.issue != null) {
            return AmlPaymentOutcome.Unavailable
        }

        val asset = tokenName?.uppercase() ?: "USDT"
        if (pending.blockingPayment(txId, address, asset) != null) return AmlPaymentOutcome.Pending

        val submission = authorizeSubmission(authorization, canSubmit) ?: return AmlPaymentOutcome.Unavailable
        val payer = centralAddressLocalRepository.get() ?: return AmlPaymentOutcome.Unavailable
        val quote = confirmedQuote ?: reports.quoteAmlPayment(payer.address, submission).getOrThrow()
        val amount = quote.totalSun.toBigInteger()

        if (quote.payerAddress != payer.address) return AmlPaymentOutcome.PayerChanged
        if (amount.signum() <= 0) return AmlPaymentOutcome.Rejected(AmlError.QuoteChanged)

        val (signed, bandwidth) = try {
            val balance = tron.addressUtilities.getTrxBalance(payer.address)
            if (balance < amount) return AmlPaymentOutcome.InsufficientBalance(amount)

            signPayment(payer, quote, amount)
        } catch (_: TronUnavailableException) {
            return AmlPaymentOutcome.Rejected(AmlError.ChainUnavailable)
        }

        val invalidation = checkBeforeSaving(payer.address, submission)
        if (invalidation != null) return invalidation

        val payment = signed.signedTxn?.toBase64() ?: return AmlPaymentOutcome.Rejected()
        if (signed.expiresAtMillis <= System.currentTimeMillis()) {
            return AmlPaymentOutcome.Rejected(AmlError.PaymentExpired)
        }

        return saveAndSubmit(
            attempt = PendingAmlTransactionLocal(
                txId = txId,
                address = address,
                token = asset,
                paymentTxId = signed.txid,
                paymentExpiresAtMillis = signed.expiresAtMillis,
            ),
            request = ProcessAmlPaymentUseCase.Params(
                userId = submission.userId,
                txHash = txId,
                address = address,
                paymentAddress = quote.paymentAddress,
                bandwidthRequired = bandwidth,
                txnBytes = payment,
                tokenName = asset,
                quotedServiceFeeSun = quote.serviceFeeSun,
                authorization = submission,
            ),
            automatic = automatic,
        )
    }

    private suspend fun authorizeSubmission(
        authorization: AmlRequestAuthorization,
        canSubmit: () -> Boolean,
    ): AmlRequestAuthorization? {
        val wallet = authorization.walletAddress
        val userId = authorization.userId
        if (profiles.getUserId() != userId) return null

        val submission = AmlRequestAuthorization(userId, wallet) {
            canSubmit() && authorization.isCurrent() &&
                auth.getWalletAddress() == wallet && network.state.value.issue == null
        }

        return submission.takeIf { it.isCurrent() }
    }

    private suspend fun checkBeforeSaving(
        payerAddress: String,
        authorization: AmlRequestAuthorization,
    ): AmlPaymentOutcome? = when {
        profiles.getUserId() != authorization.userId -> AmlPaymentOutcome.Unavailable
        centralAddressLocalRepository.get()?.address != payerAddress -> AmlPaymentOutcome.PayerChanged
        !authorization.isCurrent() -> AmlPaymentOutcome.Unavailable
        else -> null
    }

    private fun signPayment(
        payer: CentralAddressLocal,
        quote: AmlPaymentQuote,
        amount: BigInteger,
    ): Pair<SignedTransactionData, Long> {
        val key = ByteUtils.parseHex(payer.privateKey)
        try {
            val signed = tron.transactions.getSignedTrxTransaction(payer.address, quote.paymentAddress, key, amount)
            val estimate = tron.transactions.estimateBandwidthTrx(payer.address, quote.paymentAddress, key, amount)

            return signed to estimate.bandwidth
        } finally {
            key.fill(0)
        }
    }

    private suspend fun saveAndSubmit(
        attempt: PendingAmlTransactionLocal,
        request: ProcessAmlPaymentUseCase.Params,
        automatic: Boolean,
    ): AmlPaymentOutcome {
        // Сохраняем идентификатор попытки до отправки, чтобы сверить исход после перезапуска.
        val paymentId = pending.insert(attempt, automatic)
        if (paymentId == -1L) return AmlPaymentOutcome.Pending
        if (!request.authorization.isCurrent()) {
            pending.markAsError(paymentId)
            return AmlPaymentOutcome.Unavailable
        }

        return submitPayment(request).fold(
            onSuccess = { response ->
                if (response.status != PaymentStatus.FAILED) return@fold AmlPaymentOutcome.Accepted

                pending.markAsError(paymentId)
                AmlPaymentOutcome.Rejected()
            },
            onFailure = { error ->
                if (error is CancellationException) throw error
                if (!error.isDefinitiveRejection()) return@fold AmlPaymentOutcome.Pending

                pending.markAsError(paymentId)
                AmlPaymentOutcome.Rejected(error)
            },
        )
    }

    private fun Throwable.isDefinitiveRejection(): Boolean = when (this) {
        AmlError.PaymentPending, AmlError.ReportAlreadyExists -> false
        AmlError.QuoteChanged, AmlError.BandwidthUnavailable,
        AmlError.PayerBusy, AmlError.PaymentExpired, AmlError.ResourceLimit,
        is AmlError.InvalidPaymentRequest, is AmlError.InvalidTransaction -> true
        is NetworkError.HttpError -> code == 400 || code == 401 || code == 403
        is WalletRequestAuthorizationRejected -> true
        is NetworkError.UnknownError -> cause is WalletRequestAuthorizationRejected
        is ApiException -> httpCode == 400 || httpCode == 401 || httpCode == 403
        else -> false
    }
}
