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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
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
import com.profpay.wallet.presentation.viewmodel.wallet.TXDetailsViewModel
import com.profpay.wallet.presentation.viewmodel.wallet.TransactionDetailsState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlCard
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlDetailsViewModel
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlPaymentUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlTransaction
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlUiState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.PdfDownloadUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.amlTransaction
import com.profpay.wallet.presentation.viewmodel.wallet.aml.canOrderAml
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TXDetailsScreen(
    goToBack: () -> Unit,
    viewModel: TXDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val details = state
    if (details !is TransactionDetailsState.Ready) {
        WalletItemStatus(
            title = "Детали перевода",
            unavailableMessage = "Перевод недоступен. Откройте его из истории.",
            loading = details == TransactionDetailsState.Loading,
            onBack = goToBack,
        )
        return
    }

    val tx = details.transaction
    val amlViewModel = hiltViewModel<AmlDetailsViewModel>()
    val messages = rememberWalletMessages()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    CustomScaffoldWallet(
        messages = messages,
        headerHeight = 310.dp,
    ) { bottomPadding ->
        TransactionTitle(goToBack)
        SuccessCapsuleSpace()

        TransactionDetailsContent(
            tx = tx,
            walletName = details.walletName,
            trxRate = details.trxRate,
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
            focusAml = viewModel.focusAml,
            aml = {
                tx.amlTransaction()?.let { target ->
                    TransactionAml(target, details.walletName, amlViewModel, messages)
                }
            },
        )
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
    focusAml: Boolean = false,
    aml: @Composable () -> Unit,
) {
    val background = MaterialTheme.colorScheme.background

    val scroll = rememberScrollState()
    var focusPending by rememberSaveable(tx.id) { mutableStateOf(focusAml) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = maxHeight),
        ) {
            TransactionHeader(tx, trxRate)

            Column(
                modifier = Modifier.fillMaxWidth()
                    .background(background, RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp))
                    .padding(start = 15.dp, end = 15.dp, top = 16.dp, bottom = 20.dp + bottomPadding),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TransactionRoute(tx, walletName, onCopy, onExplore)
                if (tx.receiverAddressId != null) {
                    val requester = remember { BringIntoViewRequester() }
                    Box(Modifier.bringIntoViewRequester(requester)) { aml() }

                    if (focusPending) {
                        LaunchedEffect(requester) {
                            withFrameNanos { }
                            requester.bringIntoView()
                            focusPending = false
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f).fillMaxWidth().background(background))
        }
    }
}

@Composable
private fun TransactionAml(
    transaction: AmlTransaction,
    walletName: String?,
    viewModel: AmlDetailsViewModel,
    messages: WalletMessages,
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

    val connection = LocalConnection.current
    val canLoadReport = connection.issue == null
    val canPay = connection.issue == null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val pending = state as? AmlUiState.Pending

    LaunchedEffect(viewModel, card, lifecycle, canLoadReport) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.loadReport(card, allowNetwork = canLoadReport)
        }
    }

    val needsPrice = state.canOrderAml
    LaunchedEffect(viewModel, card, needsPrice, canPay) {
        if (needsPrice && canPay) viewModel.loadFee(card)
    }

    LaunchedEffect(viewModel, lifecycle, card, canLoadReport, pending) {
        if (!canLoadReport || pending == null) return@LaunchedEffect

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

    if (!canLoadReport && state == AmlUiState.Loading && payment != AmlPaymentUiEvent.Loading) {
        TextButton(onClick = connection.details) { Text("Для проверки AML нужна связь") }
        return
    }

    AmlSection(
        state = state,
        walletName = walletName,
        fee = ui.fee,
        paying = payment == AmlPaymentUiEvent.Loading,
        downloading = pdf == PdfDownloadUiEvent.Loading || pdf is PdfDownloadUiEvent.Success,
        canLoadReport = canLoadReport,
        canPay = canPay,
        onRefresh = { viewModel.loadReport(card) },
        onRenewReport = { viewModel.renew(card) },
        onRetryFee = { viewModel.loadFee(card) },
        onPay = { viewModel.pay(card, it) },
        onPdf = { viewModel.downloadPdf(card) },
    )
}
