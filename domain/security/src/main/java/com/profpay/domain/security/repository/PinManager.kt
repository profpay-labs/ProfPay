package com.profpay.domain.security.repository

interface PinManager {
    suspend fun hasPin(): Boolean

    suspend fun savePin(pin: String)

    suspend fun validatePin(pin: String): Boolean

    suspend fun login(pin: String): PinMatch

    suspend fun clearPin()
}

enum class PinMatch { Current, Other, Denied }

class PinRetryAfter(
    val seconds: Int,
) : Exception()
