package com.profpay.feature.settings.presentation.main

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.model.ProfileState
import com.profpay.feature.settings.presentation.model.SettingsProfile
import com.profpay.feature.settings.presentation.model.SettingsTheme
import com.profpay.wallet.presentation.ui.theme.WalletTheme

@Preview(name = "Настройки · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightSettingsPreview() = SettingsPreview(dark = false)

@Preview(name = "Настройки · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkSettingsPreview() = SettingsPreview(dark = true)

@Composable
private fun SettingsPreview(dark: Boolean) {
    val profile = SettingsProfile(10428, "preview-app", 123456, "demo_wallet")

    WalletTheme(isDarkTheme = dark) {
        SettingsScreen(
            currentTheme = if (dark) SettingsTheme.DARK else SettingsTheme.LIGHT,
            onThemeSelected = {},
            onAccount = {},
            onAml = {},
            onNotifications = {},
            onSecurity = {},
            profileState = ProfileState.Ready(profile),
            appNotifications = true,
            telegramNotifications = true,
            autoAml = true,
            biometric = true,
            frame = SettingsFrame(),
        )
    }
}
