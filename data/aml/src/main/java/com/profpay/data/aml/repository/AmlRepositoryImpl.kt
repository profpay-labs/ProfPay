package com.profpay.data.aml.repository

import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.exception.safeApiCall
import com.profpay.data.aml.api.AmlApi
import com.profpay.data.aml.dto.AmlPaymentResponseDto
import com.profpay.data.aml.dto.AmlReportDto
import com.profpay.data.aml.dto.CreateAmlPaymentRequest
import com.profpay.data.aml.dto.RenewAmlReportRequest
import com.profpay.data.aml.mapper.toDomain
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlPaymentResult
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.repository.AmlRepository
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class AmlRepositoryImpl @Inject constructor(
    private val amlApi: AmlApi,
    private val json: Json,
) : AmlRepository {

    override suspend fun quoteAmlPayment(
        payerAddress: String,
        authorization: AmlRequestAuthorization,
    ): Result<AmlPaymentQuote> =
        safeApiCall(json) { amlApi.quoteAmlPayment(payerAddress, authorization.toWalletAuthorization()) }.mapCatching { quote ->
            require(
                quote.serviceFeeSun > 0 && quote.bandwidthFeeSun >= 0 &&
                    quote.totalSun >= quote.serviceFeeSun && quote.totalSun - quote.serviceFeeSun == quote.bandwidthFeeSun &&
                    quote.paymentAddress.isNotBlank(),
            )

            AmlPaymentQuote(
                serviceFeeSun = quote.serviceFeeSun,
                bandwidthFeeSun = quote.bandwidthFeeSun,
                totalSun = quote.totalSun,
                paymentAddress = quote.paymentAddress,
                payerAddress = payerAddress,
            )
        }

    override suspend fun getAmlReport(
        txHash: String,
        address: String,
        userId: Long,
        tokenName: String,
        authorization: AmlRequestAuthorization,
        paymentTxId: String?,
        paymentExpiresAtMillis: Long?,
    ): Result<AmlReport> {
        val apiResult: Result<AmlReportDto> = safeApiCall(json) {
            amlApi.getAmlReport(
                txHash = txHash,
                address = address,
                userId = userId,
                tokenName = tokenName,
                authorization = authorization.toWalletAuthorization(),
                paymentTxId = paymentTxId,
                paymentExpiresAtMillis = paymentExpiresAtMillis,
            )
        }

        return apiResult
            .map { dto -> dto.toDomain() }
            .recoverCatching { error ->
                throw error.toAmlError(txHash)
            }
    }

    override suspend fun renewAmlReport(
        txHash: String,
        address: String,
        userId: Long,
        tokenName: String,
        authorization: AmlRequestAuthorization,
    ): Result<AmlReport> {
        val apiResult: Result<AmlReportDto> = safeApiCall(json) {
            amlApi.renewAmlReport(
                txHash = txHash,
                request = RenewAmlReportRequest(
                    address = address,
                    userId = userId,
                    tokenName = tokenName,
                ),
                authorization = authorization.toWalletAuthorization(),
            )
        }

        return apiResult
            .map { dto -> dto.toDomain() }
            .recoverCatching { error -> throw error.toAmlRenewError(txHash) }
    }

    override suspend fun createAmlPayment(
        userId: Long,
        txHash: String,
        address: String,
        paymentAddress: String,
        bandwidthRequired: Long,
        txnBytes: String,
        tokenName: String?,
        quotedServiceFeeSun: Long?,
        authorization: AmlRequestAuthorization,
    ): Result<AmlPaymentResult> {
        val apiResult: Result<AmlPaymentResponseDto> = safeApiCall(json) {
            amlApi.createAmlPayment(
                request = CreateAmlPaymentRequest(
                    userId = userId,
                    txHash = txHash,
                    address = address,
                    paymentAddress = paymentAddress,
                    bandwidthRequired = bandwidthRequired,
                    txnBytes = txnBytes,
                    tokenName = tokenName,
                    quotedServiceFeeSun = quotedServiceFeeSun,
                ),
                authorization = authorization.toWalletAuthorization(),
            )
        }

        return apiResult
            .map { dto -> dto.toDomain() }
            .recoverCatching { error -> throw error.toAmlPaymentError() }
    }

    override suspend fun downloadAmlPdf(
        userId: Long,
        txHash: String,
        address: String,
        tokenName: String,
        authorization: AmlRequestAuthorization,
    ): Result<ByteArray> = runCatching {
        val response = amlApi.downloadAmlPdf(userId, txHash, address, tokenName, authorization.toWalletAuthorization())

        if (!response.isSuccessful) {
            val status = response.code()
            response.errorBody()?.close()
            throw NetworkError.HttpError(status, errorBody = null)
        }

        response.body()?.use { it.bytes() } ?: throw AmlError.ReportNotFound(txHash)
    }.recoverCatching { e ->
        throw e.toAmlError(txHash)
    }

    private fun AmlRequestAuthorization.toWalletAuthorization() = WalletRequestAuthorization(walletAddress, isCurrent)

    private fun Throwable.toAmlError(txHash: String): Throwable = when (this) {
        is NetworkError.HttpError -> when {
            isNotFound -> AmlError.ReportNotFound(txHash)
            code == 503 -> AmlError.ProviderUnavailable(this)
            else -> this
        }
        is ApiException -> when {
            isNotFound -> AmlError.ReportNotFound(txHash)
            httpCode == 503 -> AmlError.ProviderUnavailable(this)
            else -> this
        }
        else -> this
    }

    private fun Throwable.toAmlRenewError(txHash: String): Throwable = when (this) {
        is NetworkError.HttpError -> when {
            isNotFound -> AmlError.ReportNotFound(txHash)
            isTooManyRequests -> AmlError.RenewCooldownNotExpired(txHash)
            code == 503 -> AmlError.ProviderUnavailable(this)
            else -> this
        }
        is ApiException -> when {
            isNotFound -> AmlError.ReportNotFound(txHash)
            isTooManyRequests -> AmlError.RenewCooldownNotExpired(txHash)
            httpCode == 503 -> AmlError.ProviderUnavailable(this)
            else -> this
        }
        else -> this
    }

    private fun Throwable.toAmlPaymentError(): Throwable = when (this) {
        is ApiException -> when (errorCode) {
            "AML_QUOTE_CHANGED" -> AmlError.QuoteChanged
            "AML_BANDWIDTH_UNAVAILABLE" -> AmlError.BandwidthUnavailable
            "AML_PAYMENT_INVALID", "INVALID_TRON_TRANSFER", "INVALID_TRON_SIGNATURE", "TRON_PREFLIGHT_REJECTED" ->
                AmlError.InvalidPaymentRequest(message)
            "AML_PAYMENT_PENDING" -> AmlError.PaymentPending
            "AML_PAYMENT_EXPIRED" -> AmlError.PaymentExpired
            "TRANSFER_BALANCE_LOCKED" -> AmlError.PayerBusy
            "TRANSFER_CREDIT_LIMIT" -> AmlError.ResourceLimit
            "AML_REPORT_EXISTS" -> AmlError.ReportAlreadyExists
            "AML_TARGET_UNAVAILABLE" -> AmlError.InvalidTransaction("", "Transfer is not available for screening")
            else -> this
        }
        is NetworkError.HttpError -> when {
            code == 400 -> AmlError.InvalidPaymentRequest(errorBody ?: "Bad request")
            isServerError -> AmlError.ResourcePurchaseFailed(this)
            else -> this
        }
        else -> this
    }
}
