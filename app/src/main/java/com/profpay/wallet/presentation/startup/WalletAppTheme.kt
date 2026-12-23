package com.profpay.wallet.presentation.startup

import androidx.activity.ComponentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import com.profpay.domain.config.repository.ThemeRepository
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme

@Composable
internal fun WalletAppTheme(
    activity: ComponentActivity,
    theme: Int,
    content: @Composable () -> Unit,
) {
    val dark = when (theme) {
        ThemeRepository.LIGHT -> false
        ThemeRepository.DARK -> true
        else -> isSystemInDarkTheme()
    }

    WalletNavigationBottomBarTheme(activity, dark, content)
}
