package com.profpay.feature.settings.presentation.notifications

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.SettingsDivider
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.SettingsGroup
import com.profpay.feature.settings.presentation.components.SettingsIntro
import com.profpay.feature.settings.presentation.components.SettingsLayout
import com.profpay.feature.settings.presentation.components.SettingsRow
import com.profpay.feature.settings.presentation.components.SettingsSwitch
import com.profpay.feature.settings.presentation.model.ProfileState
import com.profpay.core.ui.R as UiR

@Composable
fun NotificationsScreen(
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
    frame: SettingsFrame,
) {
    val profile = (state as? ProfileState.Ready)?.profile
    val note = when {
        state == ProfileState.Unavailable -> stringResource(R.string.settings_telegram_unavailable)
        profile?.linked == true -> stringResource(R.string.settings_telegram_preferences)
        else -> null
    }

    SettingsLayout(stringResource(R.string.settings_notifications), frame, onBack = onBack) {
        SettingsIntro(
            icon = UiR.drawable.pp_ui_settings_bell,
            title = stringResource(R.string.settings_notifications_title),
            subtitle = if (privateNotices) {
                stringResource(R.string.settings_notifications_private)
            } else {
                stringResource(R.string.settings_notifications_description)
            },
        )

        SettingsGroup(note = note) {
            SettingsSwitch(
                icon = UiR.drawable.pp_ui_settings_phone,
                title = stringResource(R.string.settings_channels_app),
                subtitle = stringResource(R.string.settings_notifications_android),
                checked = appEnabled,
            ) { onSystemSettings() }

            if (profile != null) {
                SettingsDivider()
                if (profile.linked) {
                    SettingsSwitch(
                        icon = R.drawable.pp_settings_telegram,
                        title = stringResource(R.string.settings_notifications_telegram),
                        subtitle = profile.handle ?: stringResource(R.string.settings_telegram_id, profile.telegramId.toString()),
                        checked = telegramEnabled,
                        onChange = onTelegramChange,
                    )
                } else {
                    SettingsRow(R.drawable.pp_settings_telegram, stringResource(R.string.settings_telegram_link)) {
                        onLink(profile.appId)
                    }
                }
            }
        }

        SettingsGroup(
            note = stringResource(R.string.settings_notifications_service_note),
        ) {
            SettingsRow(
                icon = UiR.drawable.pp_ui_settings_bell,
                title = stringResource(R.string.settings_notifications_service),
                value = stringResource(
                    if (serviceVisible) R.string.settings_notifications_service_visible else R.string.settings_notifications_service_hidden,
                ),
                onClick = onServiceSettings,
            )
        }
    }
}
