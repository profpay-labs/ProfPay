package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.R
import com.profpay.wallet.notification.NotificationUtils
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
import com.profpay.wallet.security.EmergencyPrivacy

@Composable
fun SettingsNotificationsScreen(
    goToBack: () -> Unit,
    viewModel: SettingsViewModel,
    account: SettingsAccountViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val profile by account.state.collectAsStateWithLifecycle()
    val telegram by viewModel.telegramEnabled.collectAsStateWithLifecycle()

    var serviceVisible by remember(context) { mutableStateOf(NotificationUtils.serviceVisible(context)) }
    val issue = LocalConnection.current.issue

    LifecycleResumeEffect(issue) {
        serviceVisible = NotificationUtils.serviceVisible(context)
        if (issue == null) account.refreshTelegram()
        onPauseOrDispose { }
    }

    WithSettingsMessages(viewModel) { messages ->
        fun openSettings(intent: Intent) {
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                messages.signal("Уведомления", "Откройте настройки уведомлений ProfPay в Android.", transient = true)
            }
        }

        NotificationsContent(
            state = profile,
            appEnabled = notificationsAllowed(),
            privateNotices = WalletSpace.current == WalletSpace.Primary && EmergencyPrivacy.active(context),
            telegramEnabled = telegram,
            onTelegramChange = viewModel::setTelegramEnabled,
            onBack = goToBack,
            onLink = { context.openSettingsBot(it, messages) },
            onSystemSettings = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                openSettings(intent)
            },
            serviceVisible = serviceVisible,
            onServiceSettings = { openSettings(NotificationUtils.serviceSettings(context)) },
        )
    }
}

@Composable
internal fun NotificationsContent(
    state: ProfileState,
    appEnabled: Boolean,
    privateNotices: Boolean,
    telegramEnabled: Boolean,
    onTelegramChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onLink: (String) -> Unit,
    onSystemSettings: () -> Unit,
    serviceVisible: Boolean,
    onServiceSettings: () -> Unit,
) {
    val profile = (state as? ProfileState.Ready)?.profile
    val note = when {
        state == ProfileState.Unavailable -> "Не удалось загрузить данные Telegram."
        profile?.linked == true -> "Здесь сохраняется ваш выбор. Настроить рассылку можно в Telegram-боте."
        else -> null
    }

    SettingsLayout("Уведомления", onBack = onBack) {
        SettingsIntro(
            icon = R.drawable.pp_settings_bell,
            title = "Уведомления ProfPay",
            subtitle = if (privateNotices) {
                "С двумя PIN вы увидите только «Новое событие». Чтобы открыть подробности, введите основной PIN."
            } else {
                "Переводы, отчёты AML и изменения по сделкам."
            },
        )

        SettingsGroup(note = note) {
            SettingsSwitch(
                icon = R.drawable.pp_settings_phone,
                title = "В приложении",
                subtitle = "Управление в настройках Android",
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

        SettingsGroup(
            note = "Отключите только канал «Фоновая доставка» в Android. Уведомления об операциях продолжат приходить.",
        ) {
            SettingsRow(
                icon = R.drawable.pp_settings_bell,
                title = "Статус фоновой доставки",
                value = if (serviceVisible) "Виден" else "Скрыт",
                onClick = onServiceSettings,
            )
        }
    }
}
