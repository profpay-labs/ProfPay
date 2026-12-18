package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.settings.SettingsDivider
import com.profpay.wallet.presentation.ui.feature.settings.SettingsGroup
import com.profpay.wallet.presentation.ui.feature.settings.SettingsIntro
import com.profpay.wallet.presentation.ui.feature.settings.SettingsLayout
import com.profpay.wallet.presentation.ui.feature.settings.SettingsRow
import com.profpay.wallet.presentation.ui.feature.settings.SettingsSwitch
import com.profpay.wallet.presentation.ui.widgets.openSettingsBot
import com.profpay.wallet.presentation.viewmodel.settings.ProfileState
import com.profpay.wallet.presentation.viewmodel.settings.SettingsAccountViewModel
import com.profpay.wallet.presentation.viewmodel.settings.SettingsViewModel

@Composable
fun SettingsNotificationsScreen(
    goToBack: () -> Unit,
    viewModel: SettingsViewModel,
    account: SettingsAccountViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val profile by account.state.collectAsStateWithLifecycle()
    val telegram by viewModel.telegramEnabled.collectAsStateWithLifecycle()

    val issue = LocalConnection.current.issue
    LifecycleResumeEffect(issue) {
        if (issue == null) account.refreshTelegram()
        onPauseOrDispose { }
    }

    WithSettingsMessages(viewModel) { messages ->
        NotificationsContent(
            state = profile,
            appEnabled = notificationsAllowed(),
            telegramEnabled = telegram,
            onTelegramChange = viewModel::setTelegramEnabled,
            onBack = goToBack,
            onLink = { context.openSettingsBot(it, messages) },
            onSystemSettings = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    messages.signal("Уведомления", "Откройте настройки уведомлений ProfPay в Android.", transient = true)
                }
            },
        )
    }
}

@Composable
internal fun NotificationsContent(
    state: ProfileState,
    appEnabled: Boolean,
    telegramEnabled: Boolean,
    onTelegramChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onLink: (String) -> Unit,
    onSystemSettings: () -> Unit,
) {
    val profile = (state as? ProfileState.Ready)?.profile
    val note = when {
        state == ProfileState.Unavailable -> "Не удалось загрузить данные Telegram."
        profile?.linked == true -> "Выбор Telegram сохраняется на этом устройстве. Рассылкой управляет бот."
        else -> null
    }

    SettingsLayout("Уведомления", onBack = onBack) {
        SettingsIntro(
            icon = R.drawable.pp_settings_bell,
            title = "Каналы уведомлений",
            subtitle = "Выберите, где получать уведомления от ProfPay.",
        )

        SettingsGroup(note = note) {
            SettingsSwitch(
                icon = R.drawable.pp_settings_phone,
                title = "В приложении",
                subtitle = "Настройки Android",
                checked = appEnabled,
            ) { onSystemSettings() }

            if (profile != null) {
                SettingsDivider()
                if (profile.linked) {
                    SettingsSwitch(
                        icon = R.drawable.pp_settings_telegram,
                        title = "В Telegram",
                        subtitle = profile.handle ?: "Telegram ID ${profile.telegramId}",
                        checked = telegramEnabled,
                        onChange = onTelegramChange,
                    )
                } else {
                    SettingsRow(R.drawable.pp_settings_telegram, "Привязать Telegram") {
                        onLink(profile.appId)
                    }
                }
            }
        }
    }
}
