package com.profpay.wallet.presentation.ui.theme

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration

private val graphite = Color(0xFF111417)

internal val compactScreenHeight: Boolean
    @Composable get() = LocalConfiguration.current.screenHeightDp < 730

val ColorScheme.isGraphite get() = background == graphite
val ColorScheme.greenColor get() = if (isGraphite) Color(0xFF74E6BD) else Color(0xFF007957)
val ColorScheme.redColor get() = error
val ColorScheme.transparent get() = Color.Transparent

private val DarkColorPalette = darkColorScheme(
    primary = Color(0xFF8BF0CB),
    onPrimary = Color(0xFF08352D),
    primaryContainer = Color(0xFF183B31),
    onPrimaryContainer = Color(0xFF91F1CE),
    secondary = Color(0xFF8BF0CB),
    secondaryContainer = Color(0xFF282D33),
    onSecondaryContainer = Color(0xFFBCC5D0),
    background = graphite,
    onBackground = Color(0xFFF6F7F8),
    surface = Color(0xFF1E2227),
    onSurface = Color(0xFFF6F7F8),
    surfaceContainerLowest = Color(0xFF15191D),
    surfaceContainerLow = Color(0xFF1E2227),
    surfaceContainer = Color(0xFF282D33),
    surfaceContainerHigh = Color(0xFF282D33),
    surfaceContainerHighest = Color(0xFF282D33),
    surfaceBright = Color(0xFF3B434C),
    surfaceVariant = Color(0xFF282D33),
    onSurfaceVariant = Color(0xFFA8B2BE),
    outline = Color(0xFF8894A1),
    outlineVariant = Color(0xFF2D343B),
    error = Color(0xFFFF9999),
    surfaceTint = Color.Transparent,
)

private val LightColorPalette = lightColorScheme(
    primary = Color(0xFF2258D7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4EDFF),
    onPrimaryContainer = Color(0xFF1749C5),
    secondary = Color(0xFF2258D7),
    secondaryContainer = Color(0xFFEAF0FF),
    onSecondaryContainer = Color(0xFF53627D),
    background = Color(0xFFF3F5FA),
    onBackground = Color(0xFF101C35),
    surface = Color.White,
    onSurface = Color(0xFF101C35),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFE9EFFA),
    surfaceContainerHigh = Color(0xFFF3F5FA),
    surfaceContainerHighest = Color.White,
    surfaceBright = Color(0xFFDCE5F5),
    surfaceVariant = Color(0xFFEEF2F9),
    onSurfaceVariant = Color(0xFF596985),
    outline = Color(0xFF73809A),
    outlineVariant = Color(0xFFE1E7F1),
    error = Color(0xFFB32C40),
    surfaceTint = Color.Transparent,
)

@Composable
internal fun WalletTheme(isDarkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDarkTheme) DarkColorPalette else LightColorPalette,
        typography = WalletTypography,
        shapes = Shapes,
        content = content,
    )
}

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

internal fun ComponentActivity.applyWalletBars(isDarkTheme: Boolean, immersive: Boolean = false) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        navigationBarStyle = when {
            immersive -> SystemBarStyle.dark(Color.Transparent.toArgb())
            isDarkTheme -> SystemBarStyle.dark(graphite.toArgb())
            else -> SystemBarStyle.light(Color.White.toArgb(), Color.White.toArgb())
        },
    )
}
