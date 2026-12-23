package com.profpay.feature.transfer.presentation.send

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import java.math.BigDecimal

@Preview(name = "Отправка · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightSendPreview() = SendPreview(dark = false)

@Preview(name = "Отправка · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkSendPreview() = SendPreview(dark = true)

@Composable
private fun SendPreview(dark: Boolean) {
    val token = TokenType.USDT

    WalletTheme(isDarkTheme = dark) {
        SendScreen(
            token = token,
            balance = BigDecimal("200"),
            address = "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb",
            amount = "25",
            rate = BigDecimal("0.27"),
            invalidAddress = false,
            warning = null,
            estimating = false,
            commission = BigDecimal("3.5"),
            onAddressChange = {},
            onAmountChange = {},
            onContinue = {},
            header = {
                Text(
                    text = stringResource(R.string.transfer_title, token.shortName),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                )
            },
            onCopyAddress = {},
            pasteError = { _, _ -> },
        )
    }
}
