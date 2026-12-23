package com.profpay.feature.home.presentation

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import kotlinx.coroutines.flow.flowOf

@Preview(name = "Кошелёк · светлая", widthDp = 390, heightDp = 780)
@Preview(name = "Кошелёк · тёмная", widthDp = 390, heightDp = 780, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WalletHomePreview() {
    HomePreview(page = 0)
}

@Preview(name = "История · пустая", widthDp = 360, heightDp = 720)
@Composable
private fun WalletHomeEmptyHistoryPreview() {
    HomePreview(page = 1)
}

@Composable
private fun HomePreview(page: Int) {
    val portfolio = valuePortfolio(
        walletName = "Кошелёк 1",
        tokens = listOf(
            TokenLocal(addressId = 1, tokenName = "TRX", balance = 450_000_000.toBigInteger()),
            TokenLocal(addressId = 1, tokenName = "USDT", balance = 1_158_600_000.toBigInteger()),
        ),
        rate = "0.28".toBigDecimal(),
        changes = mapOf("TRX" to 1.84, "USDT" to 0.02),
    )
    val pages = remember { flowOf(PagingData.empty<TransactionSummary>()) }

    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        HomeScreen(
            pagerState = rememberPagerState(initialPage = page) { 2 },
            state = HomeUiState(walletId = 1, portfolio = portfolio),
            historyPages = pages,
            issue = null,
            bottomPadding = 0.dp,
            onRefresh = { false },
            onConnectionDetails = {},
            onSendAsset = { _, _ -> },
            onSystemTrx = {},
            onTokenClick = {},
            onTransactionClick = {},
            walletHeader = { PreviewHeader(it) },
            historyHeader = { PreviewHeader(stringResource(R.string.home_history_title)) },
            offlineArtwork = { _, _ -> },
            offlineStatus = {},
        )
    }
}

@Composable
private fun PreviewHeader(title: String) {
    Text(
        text = title,
        modifier = Modifier.padding(horizontal = 21.dp, vertical = 23.dp),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onPrimary,
    )
}
