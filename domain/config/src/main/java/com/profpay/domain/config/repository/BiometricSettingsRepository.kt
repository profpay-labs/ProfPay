package com.profpay.domain.config.repository

import kotlinx.coroutines.flow.StateFlow

data class BiometricSettings(val enabled: Boolean, val hidden: Boolean)

interface BiometricSettingsRepository {
    val settings: StateFlow<BiometricSettings>

    fun setEnabled(enabled: Boolean)
}
