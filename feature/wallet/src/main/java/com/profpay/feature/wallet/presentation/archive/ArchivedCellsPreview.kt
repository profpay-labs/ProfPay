package com.profpay.feature.wallet.presentation.archive

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import java.math.BigInteger

@Preview(name = "Архив с адресом", widthDp = 360, heightDp = 720)
@Preview(name = "Архив с адресом · тёмная", widthDp = 360, heightDp = 720, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ArchivedCellsWithBalancePreview() {
    val address = WalletAddressLocal(1, 1, "Tron", "TExampleArchiveAddress000000000000", "", false, -1, 1)
    val balance = TokenBalanceLocal(1, "USDT", BigInteger.valueOf(25_000_000L), BigInteger.ZERO)

    ArchivedCellsPreview(listOf(AddressWithTokensLocal(address, listOf(balance))))
}

@Preview(name = "Архив пуст", widthDp = 360, heightDp = 720)
@Preview(name = "Архив пуст · тёмная", widthDp = 360, heightDp = 720, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun EmptyArchivedCellsPreview() {
    ArchivedCellsPreview(emptyList())
}

@Composable
private fun ArchivedCellsPreview(addresses: List<AddressWithTokensLocal>) {
    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        Column(Modifier.fillMaxSize().walletBackdrop()) {
            ArchivedCellsScreen(
                token = TokenType.USDT,
                addresses = addresses,
                bottomPadding = 0.dp,
                onOpenAddress = {},
            )
        }
    }
}
