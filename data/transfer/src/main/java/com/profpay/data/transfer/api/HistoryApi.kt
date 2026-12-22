package com.profpay.data.transfer.api

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

interface HistoryApi {
    @POST("transfers/history")
    suspend fun page(@Body request: HistoryRequest): HistoryPage
}

@Serializable
class HistoryRequest(val after: Long, val limit: Int = 100, val reserve: ReserveAccess? = null)

@Serializable
data class HistoryPage(
    val address: String,
    val transfers: List<ConfirmedTransfer>,
    val hasMore: Boolean,
    val derivedIndices: List<Int>? = null,
)

@Serializable
data class ConfirmedTransfer(
    val id: Long,
    val txId: String,
    val eventKey: String,
    val blockHeight: Long,
    val timestamp: Long,
    val sender: String,
    val recipient: String,
    val token: String,
    val amount: String,
    val externalDeposit: Boolean = false,
)
