package com.profpay.feature.auth.presentation.components

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.profpay.feature.auth.R
import com.profpay.wallet.presentation.ui.theme.WalletTheme

@Preview(name = "PIN · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightPinScreenPreview() = PinScreenPreview(dark = false)

@Preview(name = "PIN · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkPinScreenPreview() = PinScreenPreview(dark = true)

@Composable
private fun PinScreenPreview(dark: Boolean) {
    WalletTheme(isDarkTheme = dark) {
        PinScreenLayout(
            prompt = stringResource(R.string.pin_enter),
            enteredDigits = 2,
            snackbarHostState = remember { SnackbarHostState() },
            onDigit = {},
            onDelete = {},
            onBiometric = {},
        )
    }
}
