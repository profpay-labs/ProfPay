package com.profpay.feature.settings.presentation.security

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.wallet.presentation.ui.theme.WalletTheme

@Preview(name = "Безопасность · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightSecurityPreview() = SecurityPreview(dark = false)

@Preview(name = "Безопасность · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkSecurityPreview() = SecurityPreview(dark = true)

@Composable
private fun SecurityPreview(dark: Boolean) {
    WalletTheme(isDarkTheme = dark) {
        SecurityScreen(
            frame = SettingsFrame(),
            biometry = true,
            onBiometryChange = {},
            goToBack = {},
            goToLock = {},
            goToEmergency = {},
            goToDevices = {},
            goToBackups = {},
        )
    }
}
