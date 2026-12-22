package com.profpay.wallet.workers

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.profpay.wallet.PrefKeys.AUTO_CHECK_AML
import com.profpay.wallet.R
import com.profpay.wallet.security.EmergencyPrivacy

internal object AutomaticAmlHistory {
    private const val ENABLED_SINCE = "auto_aml_history_since"

    @Synchronized
    fun enabledSince(context: Context): Long? {
        if (EmergencyPrivacy.active(context)) return null

        val preferences = preferences(context)
        if (!preferences.getBoolean(AUTO_CHECK_AML, true)) return null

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
            putBoolean(AUTO_CHECK_AML, enabled)
            putLong(ENABLED_SINCE, System.currentTimeMillis())
        }
    }

    @Synchronized
    fun resetSince(context: Context) {
        preferences(context).edit { putLong(ENABLED_SINCE, System.currentTimeMillis()) }
    }

    private fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences(context.getString(R.string.preference_file_key), Context.MODE_PRIVATE)
}
