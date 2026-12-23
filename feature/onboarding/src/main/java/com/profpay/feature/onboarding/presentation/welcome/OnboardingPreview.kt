package com.profpay.feature.onboarding.presentation.welcome

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.profpay.wallet.presentation.ui.theme.WalletTheme

@Preview(name = "Приветствие · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightPreview() = OnboardingPreview(dark = false)

@Preview(name = "Приветствие · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkPreview() = OnboardingPreview(dark = true)

@Composable
private fun OnboardingPreview(dark: Boolean) {
    WalletTheme(isDarkTheme = dark) {
        WelcomeScreen(saving = false, onContinue = {})
    }
}
