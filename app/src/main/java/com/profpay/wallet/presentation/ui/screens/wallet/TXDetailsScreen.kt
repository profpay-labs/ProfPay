package com.profpay.wallet.presentation.ui.screens.wallet

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.wallet.model.Transaction
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.TransactionHeader
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.TransactionRoute
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.TransactionTitle
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.aml.AmlSection
import com.profpay.wallet.presentation.ui.screens.wallet.aml.openPdfFile
import com.profpay.wallet.presentation.ui.screens.wallet.aml.savePdfToDownloads
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.wallet.TXDetailsViewModel
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlPaymentUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlUiState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.PdfDownloadUiEvent
import kotlinx.coroutines.launch

@Composable
fun TXDetailsScreen(
    goToBack: () -> Unit,
    viewModel: TXDetailsViewModel = hiltViewModel(),
) {
    val preferences = sharedPref()
    val transactionId = rememberSaveable { preferences.getLong("transaction_id", 0L) }
    if (transactionId <= 0) {
        LaunchedEffect(Unit) { goToBack() }
        return
    }
    val transaction by remember(viewModel, transactionId) {
        viewModel.observeTransaction(transactionId)
    }.collectAsStateWithLifecycle(initialValue = null)

    val walletName by viewModel.walletName.collectAsStateWithLifecycle()
    val rate by viewModel.trxUsdtRate.collectAsStateWithLifecycle()
    val messages = rememberWalletMessages()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(viewModel, transaction?.walletId) {
        transaction?.let { viewModel.loadWallet(it.walletId) }
    }

    CustomScaffoldWallet(
        messages = messages,
        headerHeight = 310.dp,
    ) { bottomPadding ->
        TransactionTitle(goToBack)
        SuccessCapsuleSpace()

        val tx = transaction
        if (tx == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val colors = MaterialTheme.colorScheme
                CircularProgressIndicator(color = if (colors.isGraphite) colors.primary else colors.onPrimary)
            }
        } else {
            TransactionDetailsContent(
                tx = tx,
                walletName = walletName,
                trxRate = rate,
                bottomPadding = bottomPadding.dp,
                onCopy = { value ->
                    scope.launch {
                        val confirmation = if (value == tx.txId) "Хеш скопирован" else "Адрес скопирован"
                        messages.copy(clipboard, ClipData.newPlainText("ProfPay", value), confirmation)
                    }
                },
                onExplore = { url ->
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                    } catch (_: ActivityNotFoundException) {
                        messages.signal("Tronscan", "Не найден браузер")
                    }
                },
                aml = { TransactionAml(tx, walletName, viewModel, messages) },
            )
        }
    }
}

@Composable
internal fun TransactionDetailsContent(
    tx: Transaction,
    walletName: String?,
    trxRate: Double,
    onCopy: (String) -> Unit,
    onExplore: (String) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    aml: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.background

    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
        ) {
            TransactionHeader(tx, trxRate)

            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(background, RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp))
                    .padding(start = 15.dp, end = 15.dp, top = 16.dp, bottom = 20.dp + bottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TransactionRoute(tx, walletName, onCopy, onExplore)
                if (tx.receiverAddressId != null) aml()
            }

            Spacer(Modifier.weight(1f).fillMaxWidth().background(background))
        }
    }
}

@Composable
private fun TransactionAml(
    tx: Transaction,
    walletName: String?,
    viewModel: TXDetailsViewModel,
    messages: WalletMessages,
) {
    val state by viewModel.amlState.collectAsStateWithLifecycle()
    val fee by viewModel.amlFee.collectAsStateWithLifecycle()
    val payment by viewModel.amlPaymentEvent.collectAsStateWithLifecycle()
    val pdf by viewModel.pdfDownloadEvent.collectAsStateWithLifecycle()

    val connection = LocalConnection.current
    LaunchedEffect(viewModel, tx.txId, tx.receiverAddress, tx.tokenName, connection.issue) {
        if (connection.issue != null) return@LaunchedEffect
        viewModel.loadAmlReport(tx)
        viewModel.loadAmlFee()
    }

    LaunchedEffect(payment) {
        when (val event = payment) {
            is AmlPaymentUiEvent.Success -> messages.success("Запрос AML отправлен")
            is AmlPaymentUiEvent.Error -> messages.critical(event.title, event.message)
            AmlPaymentUiEvent.Idle, AmlPaymentUiEvent.Loading -> return@LaunchedEffect
        }
        viewModel.resetAmlPaymentEvent()
    }

    val context = LocalContext.current
    LaunchedEffect(pdf) {
        when (val event = pdf) {
            is PdfDownloadUiEvent.Success -> {
                val uri = savePdfToDownloads(context, event.pdfBytes, tx.txId)
                if (uri == null) {
                    messages.signal("Отчёт AML", "Не удалось сохранить PDF")
                } else {
                    messages.success("PDF сохранён") {
                        openPdfFile(context, uri, messages)
                    }
                }
            }
            is PdfDownloadUiEvent.Error -> messages.signal("Отчёт AML", event.message)
            PdfDownloadUiEvent.Idle, PdfDownloadUiEvent.Loading -> return@LaunchedEffect
        }
        viewModel.resetPdfDownloadEvent()
    }

    if (connection.issue != null && state !is AmlUiState.Success && payment != AmlPaymentUiEvent.Loading) {
        TextButton(onClick = connection.details) { Text("Для проверки AML нужна связь") }
        return
    }

    AmlSection(
        state = state,
        walletName = walletName,
        fee = fee,
        paying = payment == AmlPaymentUiEvent.Loading,
        downloading = pdf == PdfDownloadUiEvent.Loading || pdf is PdfDownloadUiEvent.Success,
        onRefresh = { viewModel.loadAmlReport(tx) },
        onRetryFee = { viewModel.loadAmlFee() },
        onPay = { viewModel.processAmlPayment(tx, it) },
        onPdf = { viewModel.downloadPdf(tx.txId) },
    )
}
