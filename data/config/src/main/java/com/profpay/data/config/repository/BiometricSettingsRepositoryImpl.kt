package com.profpay.data.config.repository

import android.content.SharedPreferences
import androidx.core.content.edit
import com.profpay.domain.config.repository.BiometricSettings
import com.profpay.domain.config.repository.BiometricSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class BiometricSettingsRepositoryImpl @Inject constructor(
    private val preferences: SharedPreferences,
) : BiometricSettingsRepository, SharedPreferences.OnSharedPreferenceChangeListener {
    private val current = MutableStateFlow(readSettings())
    override val settings = current.asStateFlow()

    init {
        preferences.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key == null || key == BIOMETRIC_LOGIN || key == BIOMETRY_HIDDEN) current.value = readSettings()
    }

    override fun setEnabled(enabled: Boolean) {
        preferences.edit { putBoolean(BIOMETRIC_LOGIN, enabled) }
    }

    private fun readSettings() = BiometricSettings(
        enabled = preferences.getBoolean(BIOMETRIC_LOGIN, true),
        hidden = preferences.getBoolean(BIOMETRY_HIDDEN, false),
    )

    companion object {
        const val BIOMETRIC_LOGIN = "useBiomAuth"
        const val BIOMETRY_HIDDEN = "usedBiometry"
    }
}
