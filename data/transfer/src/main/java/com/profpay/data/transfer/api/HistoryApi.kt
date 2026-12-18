package com.profpay.data.transfer.api

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST

interface HistoryApi {
    @POST("transfers/history")
    suspend fun page(@Body request: HistoryRequest): HistoryPage
}

@Serializable
data class HistoryRequest(val after: Long, val limit: Int = 100)

@Serializable
data class HistoryPage(val address: String, val transfers: List<ConfirmedTransfer>, val hasMore: Boolean)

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
)
