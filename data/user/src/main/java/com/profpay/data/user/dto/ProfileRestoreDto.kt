package com.profpay.data.user.dto

import kotlinx.serialization.Serializable

@Serializable
data class ProfileChallengeRequest(val address: String)

@Serializable
data class ProfileChallengeResponse(val id: String, val nonce: String)

@Serializable
data class ProfileRestoreRequest(
    val challengeId: String,
    val payload: String,
    val signatures: Map<String, String>,
)

@Serializable
data class ProfileRestoreResponse(val userId: Long, val appId: String? = null)

@Serializable
internal data class ProfileRestorePayload(
    val appId: String,
    val deviceToken: String,
    val wallets: List<RestoreWalletDto>,
    val central: RestoreAddressDto?,
    val enrollment: Boolean,
    val consentAccepted: Boolean,
    val expectedUserId: Long?,
)

@Serializable
internal data class RestoreWalletDto(val general: RestoreAddressDto, val sots: List<RestoreSotDto>)

@Serializable
internal data class RestoreAddressDto(val address: String, val pubKey: String)

@Serializable
internal data class RestoreSotDto(
    val address: String,
    val pubKey: String,
    val index: Int,
    val derivationIndex: Int,
)
