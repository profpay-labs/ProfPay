package com.profpay.feature.settings.presentation.backups

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.wallet.presentation.ui.theme.WalletTheme

@Preview(name = "Копии кошельков · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightWalletBackupPreview() = WalletBackupPreview(dark = false)

@Preview(name = "Копии кошельков · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkWalletBackupPreview() = WalletBackupPreview(dark = true)

@Composable
private fun WalletBackupPreview(dark: Boolean) {
    WalletTheme(isDarkTheme = dark) {
        WalletBackupScreen(
            state = BackupUiState(),
            frame = SettingsFrame(),
            onEvent = {},
            onPassword = { it.fill('\u0000') },
            onSeed = {},
            onBack = {},
        )
    }
}
