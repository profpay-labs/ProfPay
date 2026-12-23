package com.profpay.feature.transfer.presentation.details.aml

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import kotlinx.coroutines.delay

@Composable
internal fun TransactionAmlRoute(
    transaction: AmlTransaction,
    walletName: String?,
    messages: WalletMessages,
    viewModel: AmlDetailsViewModel = hiltViewModel(),
) {
    val session by viewModel.sessions.collectAsStateWithLifecycle(initialValue = null)
    var opened by remember(viewModel, transaction, session) { mutableStateOf<AmlCard?>(null) }
    DisposableEffect(viewModel, transaction, session) {
        val card = session?.let { viewModel.open(transaction) }
        opened = card

        onDispose { if (card != null) viewModel.close(card) }
    }

    val card = opened
    if (card == null) {
        val selected = session?.selection
        if (selected != null && selected.walletId != transaction.walletId) {
            Text("Для AML выберите кошелёк этой операции.")
        }
        return
    }

    key(card) {
        BoundTransactionAml(card, walletName, viewModel, messages)
    }
}

@Composable
private fun BoundTransactionAml(
    card: AmlCard,
    walletName: String?,
    viewModel: AmlDetailsViewModel,
    messages: WalletMessages,
) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    if (ui.card !== card) return

    val state = ui.report
    val payment = ui.payment
    val pdf = ui.pdf

    val connection = LocalConnectionIndicator.current
    val online = connection == null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pending = state as? AmlUiState.Pending

    LaunchedEffect(viewModel, card, lifecycle, online) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.loadReport(card, allowNetwork = online)
        }
    }

    val needsPrice = state.canOrderAml
    LaunchedEffect(viewModel, card, needsPrice, online) {
        if (needsPrice && online) viewModel.loadFee(card)
    }

    LaunchedEffect(viewModel, lifecycle, card, online, pending) {
        if (!online || pending == null) return@LaunchedEffect

        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val interval = if (pending.delayed) 30_000L else 10_000L
            while (true) {
                delay(interval)
                viewModel.loadReport(card)?.join()
            }
        }
    }

    LaunchedEffect(card, payment) {
        if (!viewModel.isCurrent(card)) return@LaunchedEffect

        when (val event = payment) {
            is AmlPaymentUiEvent.Success -> messages.success("Запрос AML отправлен")
            is AmlPaymentUiEvent.Error -> messages.critical(event.title, event.message)
            AmlPaymentUiEvent.Idle, AmlPaymentUiEvent.Loading -> return@LaunchedEffect
        }
        viewModel.consumePayment(card, payment)
    }

    val context = LocalContext.current
    LaunchedEffect(card, pdf) {
        if (!viewModel.isCurrent(card)) return@LaunchedEffect

        when (val event = pdf) {
            is PdfDownloadUiEvent.Success -> {
                val uri = savePdfToDownloads(context, event.pdfBytes, card.transaction.hash) {
                    viewModel.isCurrent(card)
                }
                if (!viewModel.isCurrent(card)) return@LaunchedEffect

                if (uri == null) {
                    messages.signal("Отчёт AML", "Не удалось сохранить PDF")
                } else {
                    messages.success("PDF сохранён") {
                        if (viewModel.isCurrent(card)) openPdfFile(context, uri, messages)
                    }
                }
            }
            is PdfDownloadUiEvent.Error -> messages.signal("Отчёт AML", event.message)
            PdfDownloadUiEvent.Idle, PdfDownloadUiEvent.Loading -> return@LaunchedEffect
        }
        viewModel.consumePdf(card, pdf)
    }

    if (connection != null && state == AmlUiState.Loading && payment != AmlPaymentUiEvent.Loading) {
        TextButton(onClick = connection.openDetails) { Text("Для проверки AML нужна связь") }
        return
    }

    AmlSection(
        state = state,
        walletName = walletName,
        fee = ui.fee,
        paying = payment == AmlPaymentUiEvent.Loading,
        downloading = pdf == PdfDownloadUiEvent.Loading || pdf is PdfDownloadUiEvent.Success,
        canLoadReport = online,
        canPay = online,
        onRefresh = { viewModel.loadReport(card) },
        onRenewReport = { viewModel.renew(card) },
        onRetryFee = { viewModel.loadFee(card) },
        onPay = { viewModel.pay(card, it) },
        onPdf = { viewModel.downloadPdf(card) },
    )
}
