package com.profpay.data.user.dto

import kotlinx.serialization.Serializable
import com.profpay.domain.user.repository.RestoreAdmission

@Serializable
data class ProfileChallengeRequest(val address: String)

@Serializable
data class ProfileChallengeResponse(val id: String, val nonce: String)

@Serializable
data class ProfileRestoreRequest(
    val challengeId: String,
    val payload: String,
    val signatures: Map<String, String>,
    val backupSignature: String? = null,
)

@Serializable
data class ProfileRestoreResponse(
    val userId: Long? = null,
    val appId: String? = null,
    val admission: String = RestoreAdmission.Allowed.name,
    val merge: MergeOfferDto? = null,
    val replacedUserId: Long? = null,
    val backupId: String? = null,
    val mergeAttemptId: String? = null,
)

@Serializable
data class MergeOfferDto(
    val token: String,
    val walletCount: Int,
    val requiresApproval: Boolean,
    val hasRecoveryFile: Boolean,
    val protectedAfterMerge: Boolean = hasRecoveryFile,
    val keepsRecoveryFile: Boolean = false,
)

@Serializable
internal data class ProfileRestorePayload(
    val appId: String,
    val deviceToken: String,
    val wallets: List<RestoreWalletDto>,
    val central: RestoreAddressDto?,
    val enrollment: Boolean,
    val consentAccepted: Boolean,
    val expectedUserId: Long?,
    val deviceModel: String?,
    val installationSecret: String?,
    val recoveryCode: String?,
    val mergeToken: String? = null,
    val backupId: String? = null,
    val mergeAttemptId: String? = null,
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
