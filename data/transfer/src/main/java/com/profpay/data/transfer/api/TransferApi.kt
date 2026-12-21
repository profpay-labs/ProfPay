package com.profpay.data.transfer.api

import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.data.transfer.dto.CreateTransferRequest
import com.profpay.data.transfer.dto.CreateTransferResponseDto
import com.profpay.data.transfer.dto.EstimateCommissionRequest
import com.profpay.data.transfer.dto.EstimateCommissionResponseDto
import com.profpay.data.transfer.dto.TransferRequestStatusDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Tag

internal interface TransferApi {

    @GET("transfers/requests/{requestId}")
    suspend fun getRequestStatus(@Path("requestId") requestId: String): Response<TransferRequestStatusDto>

    /**
     * Создать перевод криптовалюты
     */
    @POST("transfers")
    suspend fun createTransfer(
        @Body request: CreateTransferRequest,
        @Tag authorization: WalletRequestAuthorization,
    ): Response<CreateTransferResponseDto>

    /**
     * Оценить комиссию для транзакции
     */
    @POST("transfers/estimate-commission")
    suspend fun estimateCommission(
        @Body request: EstimateCommissionRequest,
    ): Response<EstimateCommissionResponseDto>
}
