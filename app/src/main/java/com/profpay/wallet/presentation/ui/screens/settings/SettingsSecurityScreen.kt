package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.core.content.edit
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.SettingsDivider
import com.profpay.wallet.presentation.ui.feature.settings.SettingsGroup
import com.profpay.wallet.presentation.ui.feature.settings.SettingsIntro
import com.profpay.wallet.presentation.ui.feature.settings.SettingsLayout
import com.profpay.wallet.presentation.ui.feature.settings.SettingsRow
import com.profpay.wallet.presentation.ui.feature.settings.SettingsSwitch
import com.profpay.wallet.presentation.ui.shared.sharedPref

@Composable
fun SettingsSecurityScreen(goToBack: () -> Unit, goToLock: () -> Unit) {
    val preferences = sharedPref()
    val showBiometry = !preferences.booleanSetting(BIOMETRY_HIDDEN, false)

    SettingsLayout("Безопасность", onBack = goToBack) {
        SettingsIntro(
            icon = if (showBiometry) R.drawable.pp_settings_finger else R.drawable.pp_settings_lock,
            title = "Вход в кошелёк",
            subtitle = if (showBiometry) "Выберите, как подтверждать вход в ProfPay." else "Для входа нужен PIN-код.",
        )

        SettingsGroup(note = if (showBiometry) "Если биометрия недоступна, войти можно по PIN-коду." else null) {
            if (showBiometry) {
                SettingsSwitch(
                    icon = R.drawable.pp_settings_finger,
                    title = "Вход по биометрии",
                    checked = preferences.booleanSetting(BIOMETRIC_LOGIN, true),
                ) { enabled ->
                    preferences.edit { putBoolean(BIOMETRIC_LOGIN, enabled) }
                }
                SettingsDivider()
            }

            SettingsRow(R.drawable.pp_settings_lock, "Сменить PIN-код", onClick = goToLock)
        }
    }
}
