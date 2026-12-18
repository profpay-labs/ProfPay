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
)

data class WalletForRestore(val general: AddressForRestore, val sots: List<SotForRestore>)
data class AddressForRestore(val address: String, val pubKey: String)
data class SotForRestore(val address: String, val pubKey: String, val index: Int, val derivationIndex: Int)
