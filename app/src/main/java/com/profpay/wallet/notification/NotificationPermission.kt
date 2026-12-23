package com.profpay.wallet.notification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
internal fun notificationsAllowed(): Boolean {
    val context = LocalContext.current
    var allowed by remember(context) { mutableStateOf(NotificationUtils.areNotificationsEnabled(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = NotificationUtils.areNotificationsEnabled(context)
    }

    return allowed
}
