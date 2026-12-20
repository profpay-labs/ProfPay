package com.profpay.wallet.presentation.ui.widgets

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.profpay.wallet.R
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

@Composable
internal fun SettingsBotWidget(onLink: () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Привяжите Telegram, чтобы получать уведомления от бота.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
            onClick = onLink,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(painterResource(R.drawable.pp_settings_telegram), null, Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text("Привязать Telegram", style = MaterialTheme.typography.labelLarge)
        }
    }
}
