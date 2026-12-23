package com.profpay.feature.wallet.presentation.address

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.presentation.history.GroupedTransactions
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import java.math.BigInteger

@Preview(name = "Адрес · светлая", widthDp = 390, heightDp = 780)
@Preview(name = "Адрес · тёмная", widthDp = 390, heightDp = 780, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun AddressWithHistoryPreview() {
    val cell = previewCell()
    val transaction = TransactionSummary(
        walletId = cell.walletId,
        transactionId = 1,
        txId = "preview-event",
        senderAddress = "TExampleSender000000000000000000000",
        receiverAddress = cell.address,
        tokenName = "USDT",
        amount = BigInteger.valueOf(25_000_000L),
        timestamp = 1_798_000_000_000L,
        transactionDate = "2026-12-23",
        type = TransactionType.RECEIVE,
        statusCode = TransactionStatusCode.SUCCESS,
        isProcessed = false,
    )

    AddressPreview(cell, GroupedTransactions.from(emptyList(), listOf(transaction)))
}

@Preview(name = "Адрес · пустая история", widthDp = 360, heightDp = 720)
@Composable
private fun AddressWithoutHistoryPreview() {
    AddressPreview(previewCell(), GroupedTransactions.from(emptyList(), emptyList()))
}

@Preview(name = "Адрес · загрузка истории", widthDp = 360, heightDp = 720)
@Composable
private fun AddressLoadingHistoryPreview() {
    AddressPreview(previewCell(), history = null)
}

@Composable
private fun AddressPreview(cell: WalletAddressLocal, history: GroupedTransactions?) {
    val balances = listOf(TokenBalanceLocal(1, "USDT", BigInteger.valueOf(25_000_000L), BigInteger.ZERO))

    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        Box(Modifier.fillMaxSize().walletBackdrop(headerHeight = 340.dp)) {
            AddressScreen(
                entry = AddressWithTokensLocal(cell, balances),
                cells = mapOf(cell.address to cell),
                token = TokenType.USDT,
                history = history,
                onBack = {},
                onTokenChange = {},
                onSend = {},
                onReceive = {},
                onDetails = {},
                onAccept = {},
                bottomPadding = 0.dp,
            )
        }
    }
}

private fun previewCell() = WalletAddressLocal(
    id = 1,
    walletId = 1,
    blockchainName = "Tron",
    address = "TExampleAddress00000000000000000000",
    publicKey = "",
    isGeneralAddress = false,
    sotIndex = 2,
    sotDerivationIndex = 2,
)
