package com.profpay.feature.transfer.presentation.details

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.feature.transfer.presentation.details.aml.AmlFeeState
import com.profpay.feature.transfer.presentation.details.aml.AmlSection
import com.profpay.feature.transfer.presentation.details.aml.AmlUiState
import com.profpay.wallet.presentation.ui.theme.WalletTheme
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import java.math.BigInteger

@Preview(name = "Детали операции · светлая", widthDp = 393, heightDp = 852)
@Composable
private fun LightDetailsPreview() = DetailsPreview(dark = false)

@Preview(name = "Детали операции · тёмная", widthDp = 393, heightDp = 852)
@Composable
private fun DarkDetailsPreview() = DetailsPreview(dark = true)

@Composable
private fun DetailsPreview(dark: Boolean) {
    val transaction = Transaction(
        id = 1,
        txId = "a".repeat(64),
        senderAddressId = null,
        receiverAddressId = 1L,
        senderAddress = "TSampleSenderForTransactionDetails",
        receiverAddress = "TSampleReceiverForTransactionDetails",
        walletId = 1,
        tokenName = "USDT",
        amount = BigInteger.valueOf(40_500_000),
        timestamp = 1_794_999_600_000,
        status = "CONFIRMED",
        isProcessed = true,
        type = TransactionType.RECEIVE,
        statusCode = TransactionStatusCode.SUCCESS,
        commission = BigInteger.ZERO,
    )
    val report = AmlReport(
        id = 1,
        amlId = "sample",
        riskScore = 32.5,
        status = AmlStatus.SUCCESS,
        signals = emptyList(),
        createdAtSeconds = 1_794_999_600,
    )

    WalletTheme(isDarkTheme = dark) {
        Column(Modifier.fillMaxSize().walletBackdrop(headerHeight = 310.dp)) {
            TransactionDetailsScreen(
                tx = transaction,
                walletName = "Wallet 1",
                trxRate = 0.27,
                onBack = {},
                onCopy = {},
                onExplore = {},
                bottomPadding = 0.dp,
            ) {
                AmlSection(
                    state = AmlUiState.Success(report),
                    walletName = "Wallet 1",
                    fee = AmlFeeState.Loading,
                    paying = false,
                    downloading = false,
                    onRefresh = {},
                    onRetryFee = {},
                    onPay = {},
                    onPdf = {},
                )
            }
        }
    }
}
