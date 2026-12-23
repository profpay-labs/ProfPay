package com.profpay.domain.security.repository

interface EmergencyAccess {
    suspend fun secondaryWalletReady(): Boolean
    suspend fun armed(): Boolean
    suspend fun disarm(requireAccess: () -> Unit = {})
    suspend fun beginVerification(): Verification

    interface Verification {
        val nextAddress: String?
        val complete: Boolean

        suspend fun verifyPhrase(phrase: String)
        suspend fun verifyReserve(bytes: ByteArray)
        suspend fun arm(requireAccess: () -> Unit = {})
    }
}
