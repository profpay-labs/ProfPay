package com.profpay.data.config.repository

import android.content.SharedPreferences
import androidx.core.content.edit

object AutoAmlPreferences {
    const val ENABLED_KEY = "auto_check_aml"
    private const val ENABLED_SINCE = "auto_aml_history_since"

    fun isEnabled(preferences: SharedPreferences): Boolean = preferences.getBoolean(ENABLED_KEY, true)

    @Synchronized
    fun enabledSince(preferences: SharedPreferences): Long? {
        if (!isEnabled(preferences)) return null

        val stored = preferences.getLong(ENABLED_SINCE, 0)
        if (stored > 0) return stored

        // На установленном приложении отсчёт начинается с первого прохода новой версии.
        return System.currentTimeMillis().also { now ->
            preferences.edit { putLong(ENABLED_SINCE, now) }
        }
    }

    @Synchronized
    fun setEnabled(preferences: SharedPreferences, enabled: Boolean) {
        preferences.edit {
            putBoolean(ENABLED_KEY, enabled)
            putLong(ENABLED_SINCE, System.currentTimeMillis())
        }
    }

    @Synchronized
    fun resetSince(preferences: SharedPreferences) {
        preferences.edit { putLong(ENABLED_SINCE, System.currentTimeMillis()) }
    }
}
