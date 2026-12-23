package com.profpay.feature.settings.presentation.notifications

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
import com.profpay.feature.settings.presentation.account.SettingsAccountViewModel
import com.profpay.feature.settings.presentation.account.openSettingsBot
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.WithSettingsMessages
import com.profpay.feature.settings.presentation.main.SettingsViewModel

@Composable
fun SettingsNotificationsRoute(
    goToBack: () -> Unit,
    viewModel: SettingsViewModel,
    frame: SettingsFrame,
    appEnabled: Boolean,
    privateNotices: Boolean,
    isServiceVisible: () -> Boolean,
    serviceSettings: () -> Intent,
    account: SettingsAccountViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val profile by account.state.collectAsStateWithLifecycle()
    val telegram by viewModel.telegramEnabled.collectAsStateWithLifecycle()

    var serviceVisible by remember(context) { mutableStateOf(isServiceVisible()) }

    LifecycleResumeEffect(frame.hasConnectionIssue) {
        serviceVisible = isServiceVisible()
        if (!frame.hasConnectionIssue) account.refreshTelegram()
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

        NotificationsScreen(
            state = profile,
            appEnabled = appEnabled,
            privateNotices = privateNotices,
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
            onServiceSettings = { openSettings(serviceSettings()) },
            frame = frame,
        )
    }
}
