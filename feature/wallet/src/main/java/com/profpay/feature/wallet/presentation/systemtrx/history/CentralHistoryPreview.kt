package com.profpay.feature.wallet.presentation.systemtrx.history

import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import java.time.LocalDate
import java.time.ZoneId

@Preview(name = "История TRX · светлая", widthDp = 390, heightDp = 780)
@Preview(name = "История TRX · тёмная", widthDp = 390, heightDp = 780, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun CentralHistoryWithTransfersPreview() {
    val address = "TExampleReserve0000000000000000000"
    val date = LocalDate.now()
    val transactions = (1L..3L).map { id ->
        val day = date.minusDays(id - 1)

        TransactionSummary(
            walletId = 0,
            transactionId = id,
            txId = "preview-$id",
            senderAddress = "TExampleSender0000000000000000000",
            receiverAddress = address,
            tokenName = "TRX",
            amount = (id * 2_500_000L).toBigInteger(),
            timestamp = day.atTime(14, 30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            transactionDate = day.toString(),
            type = TransactionType.CENTRAL_ADDRESS,
            statusCode = TransactionStatusCode.SUCCESS,
            isProcessed = false,
        )
    }

    HistoryPreview(CentralHistory.from(address, 15_000_000L.toBigInteger(), emptyList(), transactions))
}

@Preview(name = "История TRX · пустая", widthDp = 360, heightDp = 720)
@Composable
private fun CentralHistoryEmptyPreview() {
    HistoryPreview(CentralHistory("", null, emptyList()))
}

@Preview(name = "История TRX · загрузка", widthDp = 360, heightDp = 720)
@Composable
private fun CentralHistoryLoadingPreview() {
    HistoryPreview(history = null)
}

@Composable
private fun HistoryPreview(history: CentralHistory?) {
    WalletTheme(isDarkTheme = isSystemInDarkTheme()) {
        val colors = MaterialTheme.colorScheme

        CentralHistoryScreen(
            history = history,
            bottomPadding = 0.dp,
            modifier = Modifier.fillMaxSize().walletBackdrop(headerHeight = 250.dp),
            header = {
                Text(
                    text = stringResource(R.string.central_history_title),
                    modifier = Modifier.padding(horizontal = 21.dp, vertical = 23.dp),
                    color = if (colors.isGraphite) colors.onBackground else Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            },
        )
    }
}
