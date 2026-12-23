package com.profpay.feature.wallet.presentation.sots

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import java.math.BigInteger

@Preview(name = "Соты · светлая", widthDp = 390, heightDp = 780)
@Preview(name = "Соты · тёмная", widthDp = 390, heightDp = 780, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SotsWithAddressesPreview() {
    val addresses = (0..6).map { index ->
        val address = WalletAddressLocal(
            id = index + 1L,
            walletId = 1L,
            blockchainName = "Tron",
            address = "TCell${index}DemoWalletAddressNumber0000$index",
            publicKey = "",
            isGeneralAddress = index == 0,
            sotIndex = index.toByte(),
            sotDerivationIndex = index,
        )
        val usdt = TokenBalanceLocal(1, "USDT", BigInteger.valueOf(index * 25_500_000L), BigInteger.ZERO)

        AddressWithTokensLocal(address, listOf(usdt))
    }

    PreviewSots(addresses)
}

@Preview(name = "Соты · адреса недоступны", widthDp = 390, heightDp = 780)
@Composable
private fun EmptySotsPreview() {
    PreviewSots(emptyList())
}

@Composable
private fun PreviewSots(addresses: List<AddressWithTokensLocal>) {
    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        SotsScreen(
            addresses = addresses,
            token = TokenType.USDT,
            onTokenChange = {},
            onBack = {},
            onAddress = {},
            onReceive = {},
            onReplace = {},
            onArchive = {},
            bottomPadding = 0.dp,
        )
    }
}
