package com.profpay.feature.contract.presentation.overview

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.feature.contract.presentation.deal.ContractModalState
import com.profpay.feature.contract.presentation.deal.DealConfirmationContent
import com.profpay.feature.contract.presentation.deal.DealDetailsSheet
import com.profpay.feature.contract.presentation.deal.ExpertDecisionSheet
import com.profpay.feature.contract.presentation.deal.SmartContractButtonType
import com.profpay.feature.contract.presentation.deal.components.ContractProgress
import com.profpay.feature.contract.presentation.deployment.CreateContractSheet
import com.profpay.feature.contract.presentation.deployment.ReissueContractSheet
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import java.math.BigDecimal
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContractRoute(
    viewModel: GetSmartContractViewModel = hiltViewModel(),
    initialDealId: Long? = null,
    dealRequestTime: Long = 0L,
    goToSystemTRX: () -> Unit,
) {
    val connection = LocalConnectionIndicator.current
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val appId by viewModel.appId.collectAsStateWithLifecycle()
    val modal by viewModel.stateModal.collectAsStateWithLifecycle()
    val quote by viewModel.stateEstimateResourcePrice.collectAsStateWithLifecycle()
    val running by viewModel.operationRunning.collectAsStateWithLifecycle()
    val commission = quote.commission.toBigInteger().toTokenAmount()
    val canSubmit = !running && !quote.isLoading && quote.commission > 0 && connection == null

    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val messages = rememberWalletMessages()
    var creating by remember(overview?.activated, overview?.address) { mutableStateOf(false) }
    var reissuing by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel, messages) {
        viewModel.feedback.collect { messages.signal("Смарт-контракты", it) }
    }

    LaunchedEffect(viewModel, overview?.address, connection?.status) {
        if (connection != null) {
            creating = false
            reissuing = false
            viewModel.dismissDealWindow()
        } else if (overview?.address != null) {
            viewModel.getResourceQuote()
        }
    }

    fun openLink(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: ActivityNotFoundException) {
            messages.signal("Ссылка не открылась", "Установите приложение для открытия ссылки")
        }
    }

    fun copyValue(value: String) {
        scope.launch {
            messages.copy(clipboard, ClipData.newPlainText("ProfPay", value), "Скопировано")
        }
    }

    var requestedDeal by rememberSaveable(initialDealId, dealRequestTime) { mutableStateOf(initialDealId) }
    if (requestedDeal != null && modal == ContractModalState.Hidden && !creating) {
        cards.find { it.deal.dealId == requestedDeal }?.let { card ->
            DealDetailsSheet(card.deal, ::copyValue, onDismiss = { requestedDeal = null })
        }
    }

    ContractOverviewScreen(
        overview = overview,
        cards = cards,
        messages = messages,
        modifier = if (creating) Modifier.blur(2.5.dp) else Modifier,
        onCreate = {
            if (connection != null) return@ContractOverviewScreen connection.openDetails()
            when (overview?.activated) {
                true -> {
                    viewModel.getResourceQuote()
                    creating = true
                }
                false -> messages.signal(
                    "Создание контракта невозможно",
                    "У вас не активирован центральный адрес",
                    action = SignalAction("Перейти", goToSystemTRX),
                )
                null -> messages.signal("Адрес пока не проверен", "Попробуйте ещё раз позже")
            }
        },
        onReissue = {
            if (connection == null) reissuing = true else connection.openDetails()
        },
        onOpenBot = {
            if (appId.isBlank()) {
                messages.signal("Telegram", "Профиль пока не загружен")
            } else {
                openLink("https://t.me/bb_list_bot?start=wallet_${Uri.encode(appId)}")
            }
        },
        onCopy = ::copyValue,
        onExplorer = { address -> openLink("https://tronscan.org/#/address/${Uri.encode(address)}") },
        onDealAction = { action, deal ->
            if (connection == null) {
                viewModel.showDealConfirmation(action, deal)
            } else {
                connection.openDetails()
            }
        },
    )

    if (creating) {
        CreateContractSheet(
            quote = quote,
            onRetry = viewModel::getResourceQuote,
            onDismiss = { creating = false },
            onConfirm = viewModel::deploySmartContract,
        )
    }

    if (reissuing) {
        ReissueContractSheet(
            commission = commission,
            canSubmit = canSubmit,
            onDismiss = { reissuing = false },
            onConfirm = {
                reissuing = false
                viewModel.deploySmartContract(commission)
            },
        )
    }

    val current = modal
    if (current is ContractModalState.ExpertAmounts) {
        ExpertDecisionSheet(
            contract = current.deal,
            canSubmit = !running && connection == null,
            onDismiss = viewModel::dismissDealWindow,
            onConfirm = viewModel::submitExpertDecision,
        )
    } else if (current != ContractModalState.Hidden) {
        ModalBottomSheet(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = { Box(modifier = Modifier) },
            modifier = Modifier.height(IntrinsicSize.Min),
            onDismissRequest = {},
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { false }),
        ) {
            when (current) {
                is ContractModalState.Confirmation -> {
                    val unpaidCancellation = current.action == SmartContractButtonType.REJECT &&
                        current.deal.blockchainDealId == 0L

                    DealConfirmationContent(
                        commission = if (unpaidCancellation) BigDecimal.ZERO else commission,
                        canSubmit = if (unpaidCancellation) !running && connection == null else canSubmit,
                        onClose = viewModel::dismissDealWindow,
                        onConfirm = viewModel::submitDealAction,
                    )
                }
                is ContractModalState.Progress -> ContractProgress(current.text)
                is ContractModalState.ExpertAmounts, ContractModalState.Hidden -> Unit
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
