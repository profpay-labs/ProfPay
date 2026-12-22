package com.profpay.data.aml.api

import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.data.aml.dto.AmlPaymentQuoteDto
import com.profpay.data.aml.dto.AmlPaymentResponseDto
import com.profpay.data.aml.dto.AmlReportDto
import com.profpay.data.aml.dto.CreateAmlPaymentRequest
import com.profpay.data.aml.dto.RenewAmlReportRequest
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Tag

/**
 * API для работы с AML сервисом
 */
interface AmlApi {
    @GET("aml/payments/quote")
    suspend fun quoteAmlPayment(
        @Query("payerAddress") payerAddress: String,
        @Tag authorization: WalletRequestAuthorization,
    ): Response<AmlPaymentQuoteDto>

    /**
     * Получить AML отчёт по транзакции
     */
    @GET("aml/reports/{tx}")
    suspend fun getAmlReport(
        @Path("tx") txHash: String,
        @Query("address") address: String,
        @Query("userId") userId: Long,
        @Query("tokenName") tokenName: String = "USDT",
        @Tag authorization: WalletRequestAuthorization,
        @Query("paymentTxId") paymentTxId: String?,
        @Query("paymentExpiresAtMillis") paymentExpiresAtMillis: Long?,
    ): Response<AmlReportDto>

    /**
     * Обновить AML отчёт (запросить актуальные данные у провайдера)
     *
     * Ограничение: между запросами на обновление должно пройти не менее 24 часов.
     */
    @POST("aml/reports/{tx}/renew")
    suspend fun renewAmlReport(
        @Path("tx") txHash: String,
        @Body request: RenewAmlReportRequest,
        @Tag authorization: WalletRequestAuthorization,
    ): Response<AmlReportDto>

    /**
     * Создать платёж для AML проверки
     */
    @POST("aml/payments")
    suspend fun createAmlPayment(
        @Body request: CreateAmlPaymentRequest,
        @Tag authorization: WalletRequestAuthorization,
    ): Response<AmlPaymentResponseDto>

    /**
     * Скачать PDF отчёт AML
     */
    @Streaming
    @GET("aml/download")
    suspend fun downloadAmlPdf(
        @Query("user_id") userId: Long,
        @Query("tx_id") txHash: String,
        @Query("address") address: String,
        @Query("tokenName") tokenName: String,
        @Tag authorization: WalletRequestAuthorization,
    ): Response<ResponseBody>
}
