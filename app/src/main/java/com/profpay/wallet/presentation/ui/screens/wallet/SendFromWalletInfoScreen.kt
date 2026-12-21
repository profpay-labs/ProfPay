package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.connection.title
import com.profpay.wallet.presentation.ui.feature.wallet.send.ButtonSendFeature
import com.profpay.wallet.presentation.ui.feature.wallet.send.CardWithAddressForSendFromWallet
import com.profpay.wallet.presentation.ui.feature.wallet.send.SendAmountPresets
import com.profpay.wallet.presentation.ui.feature.wallet.send.SendTransferDetails
import com.profpay.wallet.presentation.ui.feature.wallet.send.SendWarningTextFeature
import com.profpay.wallet.presentation.ui.feature.wallet.send.TextFieldForSendFeature
import com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet.BottomSheetTransferConfirmation
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.sendAssetBackdrop
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.send.SendFromWalletViewModel
import kotlinx.coroutines.FlowPreview
import java.math.BigDecimal

@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun SendFromWalletInfoScreen(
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
    val currentTokenName = TokenName.valueOf(tokenName)

    var addressSending by rememberSaveable { mutableStateOf("") }
    var sumSending by rememberSaveable { mutableStateOf("") }

    val issue = LocalConnection.current.issue
    LaunchedEffect(issue, addressId, currentTokenName, confirmationSession) {
        if (issue != null) {
            viewModel.suspendReview()
            return@LaunchedEffect
        }
        if (confirmationSession == null) return@LaunchedEffect

        if (currentTokenName == TokenName.TRX) viewModel.loadTrxToUsdtRate()

        viewModel.loadAddressWithTokens(
            addressId,
            currentTokenName.blockchainName,
            currentTokenName.tokenName,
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

    LaunchedEffect(issue, addressSending, sumSending, currentTokenName, uiState.addressWithTokens, confirmationSession) {
        if (issue == null && confirmationSession != null) {
            viewModel.updateInputs(addressSending, sumSending, currentTokenName)
        }
    }

    val amount = sumSending.toBigDecimalOrNull()
    val readyTransfer = uiState.readyTransfer?.takeIf {
        issue == null && amount != null && it.amount.compareTo(amount) == 0 &&
            it.addressReceiver == addressSending && it.tokenName == currentTokenName &&
            it.addressWithTokens == uiState.addressWithTokens
    }

    review?.let {
        BottomSheetTransferConfirmation(viewModel, it, trxRate) { event ->
            if (event is TransferUiEvent.Error) {
                viewModel.requestNewQuote(addressSending, sumSending, currentTokenName)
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
            token = currentTokenName,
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

@Composable
internal fun SendForm(
    token: TokenName,
    balance: BigDecimal,
    address: String,
    amount: String,
    rate: BigDecimal,
    invalidAddress: Boolean,
    warning: String?,
    estimating: Boolean,
    commission: BigDecimal?,
    onAddressChange: (String) -> Unit,
    onAmountChange: (String) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    messages: WalletMessages = rememberWalletMessages(),
) {
    val colors = MaterialTheme.colorScheme
    val compact = compactScreenHeight
    val sectionPadding = if (compact) 5.dp else 10.dp

    val quantity = amount.toBigDecimalOrNull()
    val canContinue = commission != null && !estimating && !invalidAddress && warning == null &&
        address.isNotBlank() && quantity != null && quantity.signum() > 0 && quantity <= balance

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
            .sendAssetBackdrop(colors.isGraphite),
    ) {
        CustomTopAppBar("Отправить ${token.shortName}", goToBack = onBack, showNetwork = true)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            TextFieldForSendFeature(
                sumSending = amount,
                currentTokenName = token,
                balance = balance,
                onSumChange = onAmountChange,
                trxRate = rate,
                modifier = Modifier.padding(start = 22.dp, end = 20.dp, bottom = if (compact) 9.dp else 17.dp),
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .padding(horizontal = 16.dp, vertical = sectionPadding),
            ) {
                SendAmountPresets(balance, quantity, onAmountChange)
                SendWarningTextFeature(warning)
                CardWithAddressForSendFromWallet(
                    messages = messages,
                    title = "Адрес получателя",
                    addressSending = address,
                    onAddressChange = onAddressChange,
                    warningAddress = invalidAddress,
                )
                SendTransferDetails(
                    token = token,
                    amount = quantity,
                    estimating = estimating,
                    commission = commission,
                    modifier = Modifier.padding(top = if (compact) 10.dp else 20.dp),
                )
            }

            Spacer(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(colors.background),
            )
            ButtonSendFeature(
                onClick = onContinue,
                isButtonEnabled = canContinue,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .windowInsetsPadding(WindowInsets(bottom = bottomPadding))
                    .padding(horizontal = 16.dp, vertical = sectionPadding),
            )
        }
    }
}
