package com.profpay.wallet.presentation.ui.screens.settings

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.profpay.wallet.notification.NotificationUtils

internal const val BIOMETRIC_LOGIN = "useBiomAuth"
internal const val BIOMETRY_HIDDEN = "usedBiometry"

@Composable
internal fun SharedPreferences.booleanSetting(key: String, default: Boolean): Boolean {
    var value by remember(this, key, default) { mutableStateOf(getBoolean(key, default)) }

    DisposableEffect(this, key, default) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { preferences, changed ->
            if (changed == null || changed == key) value = preferences.getBoolean(key, default)
        }

        registerOnSharedPreferenceChangeListener(listener)
        onDispose { unregisterOnSharedPreferenceChangeListener(listener) }
    }

    return value
}

@Composable
internal fun notificationsAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember(context) { mutableStateOf(NotificationUtils.areNotificationsEnabled(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = NotificationUtils.areNotificationsEnabled(context)
    }

    return allowed
}
