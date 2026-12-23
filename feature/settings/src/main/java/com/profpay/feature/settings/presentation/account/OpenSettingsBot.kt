package com.profpay.feature.settings.presentation.account

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages

internal fun Context.openSettingsBot(appId: String, messages: WalletMessages) {
    val uri = "https://t.me/bb_list_bot".toUri().buildUpon()
        .appendQueryParameter("start", "wallet_$appId")
        .build()

    try {
        startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        messages.signal("Не удалось открыть Telegram", "Установите Telegram или браузер.", transient = true)
    }
}
