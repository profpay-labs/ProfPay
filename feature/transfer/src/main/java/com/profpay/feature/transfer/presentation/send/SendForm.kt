package com.profpay.feature.transfer.presentation.send

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import java.math.BigDecimal
import kotlinx.coroutines.launch

@Composable
fun SendForm(
    token: TokenType,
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
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copiedMessage = stringResource(R.string.transfer_copied)

    SendScreen(
        token = token,
        balance = balance,
        address = address,
        amount = amount,
        rate = rate,
        invalidAddress = invalidAddress,
        warning = warning,
        estimating = estimating,
        commission = commission,
        onAddressChange = onAddressChange,
        onAmountChange = onAmountChange,
        onContinue = onContinue,
        header = {
            CustomTopAppBar(stringResource(R.string.transfer_title, token.shortName), goToBack = onBack, showNetwork = true)
        },
        onCopyAddress = { copiedAddress ->
            scope.launch {
                val clip = ClipData.newPlainText("TRON", copiedAddress)
                messages.copy(clipboard, clip, copiedMessage)
            }
        },
        pasteError = { errorModifier, dismiss ->
            ErrorSignal(
                title = stringResource(R.string.transfer_paste_failed),
                message = stringResource(R.string.transfer_clipboard_empty),
                onDismiss = dismiss,
                modifier = errorModifier,
            )
        },
        modifier = modifier,
        bottomPadding = bottomPadding,
    )
}
