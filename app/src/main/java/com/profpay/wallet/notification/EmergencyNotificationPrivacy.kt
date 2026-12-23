package com.profpay.wallet.notification

import android.app.NotificationManager
import android.content.Context
import com.profpay.core.security.privacy.EmergencyPrivacy

internal object EmergencyNotificationPrivacy {
    @Synchronized
    fun suppress(context: Context) {
        EmergencyPrivacy.mark(context)
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }

    @Synchronized
    fun resume(context: Context, resetAml: () -> Unit) {
        if (!EmergencyPrivacy.hasMarker(context)) return

        resetAml()
        EmergencyPrivacy.clearMarker(context)
    }
}
