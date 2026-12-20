package com.profpay.domain.user.repository

import com.profpay.domain.user.model.local.UserProfile

interface ProfileRestoreRepository {
    suspend fun restore(
        profile: LocalProfileForRestore,
        sign: suspend (address: String, message: ByteArray) -> String,
    ): UserProfile
}

data class LocalProfileForRestore(
    val appId: String,
    val deviceToken: String,
    val wallets: List<WalletForRestore>,
    val central: AddressForRestore?,
    val enrollment: Boolean,
    val consentAccepted: Boolean,
    val expectedUserId: Long?,
    val installationSecret: String? = null,
    val recoveryCode: String? = null,
    val mergeToken: String? = null,
    val backup: BackupProof? = null,
    val mergeAttemptId: String? = null,
)

class BackupProof(val id: String, val sign: (ByteArray) -> String)

class BackupAccessDenied(val revocationConfirmed: Boolean) : Exception()

data class ProfileMergeOffer(
    val token: String,
    val walletCount: Int,
    val requiresApproval: Boolean,
    val hasRecoveryFile: Boolean,
    val protectedAfterMerge: Boolean = hasRecoveryFile,
    val keepsRecoveryFile: Boolean = false,
)

class ProfileMergeRequired(val offer: ProfileMergeOffer) : Exception()

enum class RestoreAdmission { Allowed, Waiting, Denied, InvalidRecoveryFile }

class ProfileAccessRequired(val admission: RestoreAdmission) : Exception()

data class WalletForRestore(val general: AddressForRestore, val sots: List<SotForRestore>)
data class AddressForRestore(val address: String, val pubKey: String)
data class SotForRestore(val address: String, val pubKey: String, val index: Int, val derivationIndex: Int)
