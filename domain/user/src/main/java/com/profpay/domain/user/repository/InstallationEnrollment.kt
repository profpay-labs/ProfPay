package com.profpay.domain.user.repository

interface InstallationEnrollment {
    suspend fun installationId(): String
    suspend fun deviceToken(): String?
    fun installationSecret(): String
}
