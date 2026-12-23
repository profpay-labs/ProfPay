package com.profpay.feature.wallet.presentation.receive

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.walletBackdrop

@Preview(name = "Получить · QR", widthDp = 360, heightDp = 720)
@Preview(name = "Получить · QR · тёмная", widthDp = 360, heightDp = 720, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ReceiveReadyPreview() {
    val address = WalletAddressLocal(1, 1, "Tron", "TExampleReceiveAddress000000000000", "", false, 1, 1)

    ReceivePreview(ReceiveState.Ready(address, "Wallet 1", "USDT"))
}

@Preview(name = "Получить · загрузка", widthDp = 360, heightDp = 720)
@Composable
private fun ReceiveLoadingPreview() {
    ReceivePreview(ReceiveState.Loading)
}

@Preview(name = "Получить · адрес недоступен", widthDp = 360, heightDp = 720)
@Composable
private fun ReceiveUnavailablePreview() {
    ReceivePreview(ReceiveState.Unavailable)
}

@Composable
private fun ReceivePreview(state: ReceiveState) {
    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        Box(Modifier.fillMaxSize().walletBackdrop(headerHeight = 560.dp)) {
            ReceiveScreen(
                state = state,
                bottomPadding = 0.dp,
                onBack = {},
                onCopy = {},
                onShare = { _, _ -> },
            )
        }
    }
}
