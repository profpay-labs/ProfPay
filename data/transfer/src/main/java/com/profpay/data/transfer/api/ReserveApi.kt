package com.profpay.data.transfer.api

import com.profpay.core.network.auth.WalletRequestAuthorization
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Tag

interface ReserveApi {
    @POST("users/devices/activation")
    suspend fun activation(
        @Body request: ActivationRequest,
        @Tag authorization: WalletRequestAuthorization,
    ): ActivationResult
}

@Serializable
class ReserveAccess(val address: String, val appId: String, val deviceToken: String)

@Serializable
class ActivationRequest(
    val reserve: ReserveAccess,
    val previousTxId: String? = null,
    val next: Activation? = null,
)

@Serializable
data class Activation(val txId: String, val expiresAt: Long)

@Serializable
data class ActivationResult(val acquired: Boolean, val pending: Activation? = null)
