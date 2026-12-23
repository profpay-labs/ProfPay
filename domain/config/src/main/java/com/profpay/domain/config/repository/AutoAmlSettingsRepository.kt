package com.profpay.domain.config.repository

import kotlinx.coroutines.flow.StateFlow

interface AutoAmlSettingsRepository {
    val enabled: StateFlow<Boolean>

    fun isEnabled(): Boolean

    fun enabledSince(): Long?

    fun resetSince()

    fun setEnabled(enabled: Boolean)
}
