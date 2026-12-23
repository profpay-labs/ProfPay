package com.profpay.data.config.repository

import android.content.SharedPreferences
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AutoAmlSettingsRepositoryImpl @Inject constructor(
    private val preferences: SharedPreferences,
) : AutoAmlSettingsRepository, SharedPreferences.OnSharedPreferenceChangeListener {

    private val current = MutableStateFlow(AutoAmlPreferences.isEnabled(preferences))
    override val enabled = current.asStateFlow()

    init {
        preferences.registerOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?) {
        if (key == AutoAmlPreferences.ENABLED_KEY || key == null) {
            current.value = AutoAmlPreferences.isEnabled(sharedPreferences)
        }
    }

    override fun isEnabled(): Boolean = AutoAmlPreferences.isEnabled(preferences)

    override fun enabledSince(): Long? = AutoAmlPreferences.enabledSince(preferences)

    override fun resetSince() = AutoAmlPreferences.resetSince(preferences)

    override fun setEnabled(enabled: Boolean) {
        AutoAmlPreferences.setEnabled(preferences, enabled)
    }
}
