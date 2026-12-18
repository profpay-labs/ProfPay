package com.profpay.core.tron.model

object InternalTransferKey {
    const val PREFIX = "internal:"
    private val format = Regex("internal:[0-9a-f]{64}")

    fun isValid(key: String): Boolean =
        format.matches(key) && key.substring(PREFIX.length).any { it != '0' }
}
