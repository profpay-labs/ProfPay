package com.profpay.wallet.presentation.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

@Composable
fun WalletNavigationBottomBarTheme(
    activity: ComponentActivity,
    isDarkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    DisposableEffect(activity, isDarkTheme) {
        activity.applyWalletBars(isDarkTheme)
        onDispose { }
    }

    WalletTheme(isDarkTheme, content)
}

fun ComponentActivity.applyWalletBars(isDarkTheme: Boolean, immersive: Boolean = false) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        navigationBarStyle = when {
            immersive -> SystemBarStyle.dark(Color.Transparent.toArgb())
            isDarkTheme -> SystemBarStyle.dark(WalletDarkBackground.toArgb())
            else -> SystemBarStyle.light(Color.White.toArgb(), Color.White.toArgb())
        },
    )
}
