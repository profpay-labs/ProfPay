package com.profpay.domain.user.repository

interface UserAgreement {
    fun isAccepted(): Boolean
    suspend fun accept(): Boolean
}
