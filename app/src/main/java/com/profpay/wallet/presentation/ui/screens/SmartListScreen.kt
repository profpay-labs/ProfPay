package com.profpay.wallet.presentation.ui.screens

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
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.wallet.AppConstants
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.smartList.SmartOverviewContent
import com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets.CreateContractSheet
import com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets.DealDetailsSheet
import com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets.ProgressIndicatorSmartModalFeature
import com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets.bottomSheetReissueContract
import com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets.confirmationSmartModalFeature
import com.profpay.wallet.presentation.viewmodel.smartcontract.GetSmartContractViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartListScreen(
    viewModel: GetSmartContractViewModel = hiltViewModel(),
    initialDealId: Long? = null,
    goToSystemTRX: () -> Unit,
) {
    val connection = LocalConnection.current
    val overview by viewModel.overview.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val appId by viewModel.appId.collectAsStateWithLifecycle()
    val modal by viewModel.stateModal.collectAsStateWithLifecycle()
    val quote by viewModel.stateEstimateResourcePrice.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val messages = rememberWalletMessages()
    var creating by remember(overview?.activated, overview?.address) { mutableStateOf(false) }
    val (_, showReissue) = bottomSheetReissueContract(quote.commission.toBigInteger().toTokenAmount(), viewModel)

    fun requestQuote() {
        viewModel.getResourceQuote(
            energy = AppConstants.SmartContract.PUBLISH_ENERGY_REQUIRED,
            bandwidth = AppConstants.SmartContract.PUBLISH_BANDWIDTH_REQUIRED,
        )
    }

    LaunchedEffect(viewModel, overview?.address, connection.issue) {
        if (connection.issue != null) {
            creating = false
            showReissue(false)
            viewModel.setSmartContractModalActive(false, null, null)
        } else if (overview?.address != null) {
            requestQuote()
        }
    }

    fun openLink(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (_: ActivityNotFoundException) {
            messages.signal("Ссылка не открылась", "Установите приложение для открытия ссылки")
        }
    }

    fun copyValue(value: String) {
        scope.launch {
            messages.copy(clipboard, ClipData.newPlainText("ProfPay", value), "Скопировано")
        }
    }

    var requestedDeal by rememberSaveable(initialDealId) { mutableStateOf(initialDealId) }
    if (requestedDeal != null && !modal.isActive && !creating) {
        cards.find { it.deal.dealId == requestedDeal }?.let { card ->
            DealDetailsSheet(card.deal, ::copyValue, onDismiss = { requestedDeal = null })
        }
    }

    SmartOverviewContent(
        overview = overview,
        cards = cards,
        messages = messages,
        modifier = if (creating) Modifier.blur(2.5.dp) else Modifier,
        onCreate = {
            if (connection.issue != null) return@SmartOverviewContent connection.details()
            when (overview?.activated) {
                true -> {
                    requestQuote()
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
        onReissue = { connection.whenOnline { showReissue(true) } },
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
            connection.whenOnline { viewModel.setSmartContractModalActive(true, action, deal) }
        },
    )

    if (creating) {
        CreateContractSheet(
            quote = quote,
            onRetry = ::requestQuote,
            onDismiss = { creating = false },
            onConfirm = { commission ->
                viewModel.deploySmartContract(
                    commission = commission,
                    energy = AppConstants.SmartContract.PUBLISH_ENERGY_REQUIRED,
                    bandwidth = AppConstants.SmartContract.PUBLISH_BANDWIDTH_REQUIRED,
                )
            },
        )
    }

    if (modal.isActive) {
        ModalBottomSheet(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = { Box(modifier = Modifier) },
            modifier = Modifier.height(IntrinsicSize.Min),
            onDismissRequest = {},
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { false }),
        ) {
            var confirmed by remember { mutableStateOf(false) }
            if (confirmed || modal.deal == null) {
                ProgressIndicatorSmartModalFeature(modal.text)
            } else {
                val submitted = confirmationSmartModalFeature(modal, messages, viewModel)
                LaunchedEffect(submitted) {
                    if (submitted) confirmed = true
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}
