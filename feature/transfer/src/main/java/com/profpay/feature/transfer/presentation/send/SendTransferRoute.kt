package com.profpay.feature.transfer.presentation.send

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.presentation.model.TransferUiEvent
import com.profpay.feature.transfer.presentation.send.review.TransferReviewSheet
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import kotlinx.coroutines.FlowPreview

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun SendTransferRoute(
    addressId: Long,
    tokenName: String,
    viewModel: SendFromWalletViewModel = hiltViewModel(),
    goToBack: () -> Unit,
    goToSystemTRX: () -> Unit,
) {
    val messages = rememberWalletMessages()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val review by viewModel.review.collectAsStateWithLifecycle()
    val confirmationSession by viewModel.confirmationSession.collectAsStateWithLifecycle()
    val trxRate by viewModel.trxToUsdtRate.collectAsStateWithLifecycle()
    val token = TokenType.valueOf(tokenName)

    var addressSending by rememberSaveable { mutableStateOf("") }
    var sumSending by rememberSaveable { mutableStateOf("") }

    val issue = LocalConnectionIndicator.current?.status
    LaunchedEffect(issue, addressId, token, confirmationSession) {
        if (issue != null) {
            viewModel.suspendReview()
            return@LaunchedEffect
        }

        if (confirmationSession == null) return@LaunchedEffect

        if (token == TokenType.TRX) viewModel.loadTrxToUsdtRate()

        viewModel.loadAddressWithTokens(
            addressId,
            token.blockchainName,
            token.tokenName,
        )
    }

    LaunchedEffect(uiState.isAddressActivated) {
        if (!uiState.isAddressActivated) {
            messages.signal(
                title = "Перевод валюты невозможен",
                message = "Для активации необходимо перейти в «Системный TRX»",
                action = SignalAction("Перейти", goToSystemTRX),
            )
        }
    }

    LaunchedEffect(
        issue, addressSending, sumSending, token, uiState.addressWithTokens, confirmationSession,
    ) {
        if (issue == null && confirmationSession != null) {
            viewModel.updateInputs(addressSending, sumSending, token)
        }
    }

    val amount = sumSending.toBigDecimalOrNull()
    val readyTransfer = uiState.readyTransfer?.takeIf {
        issue == null && amount != null && it.amount.compareTo(amount) == 0 &&
            it.addressReceiver == addressSending && it.token == token &&
            it.addressWithTokens == uiState.addressWithTokens
    }

    review?.let { activeReview ->
        val event by viewModel.transferEvent.collectAsStateWithLifecycle()

        TransferReviewSheet(
            review = activeReview,
            rate = trxRate,
            event = event,
            onDismiss = viewModel::closeReview,
            onConfirm = viewModel::onConfirmTransaction,
        ) { result ->
            if (result is TransferUiEvent.Error) {
                viewModel.requestNewQuote(addressSending, sumSending, token)
            } else {
                sumSending = ""
                viewModel.consumeTransferEvent()
            }
        }
    }

    CustomScaffoldWallet(
        messages = messages,
        keyboardController = keyboardController,
        focusManager = focusManager,
    ) { bottomPadding ->
        SendForm(
            messages = messages,
            token = token,
            balance = uiState.tokenBalance.toTokenAmount(),
            address = addressSending,
            amount = sumSending,
            rate = trxRate,
            invalidAddress = !uiState.isValidRecipientAddress && addressSending.isNotEmpty(),
            warning = issue?.title ?: uiState.warning,
            estimating = uiState.isEstimatingCommission,
            commission = readyTransfer?.commission,
            onAddressChange = { addressSending = it },
            onAmountChange = { sumSending = it },
            onContinue = {
                focusManager.clearFocus()
                keyboardController?.hide()
                readyTransfer?.let(viewModel::openReview)
            },
            onBack = goToBack,
            bottomPadding = bottomPadding.dp,
            modifier = if (review != null) Modifier.blur(2.5.dp) else Modifier,
        )
    }
}
