package com.profpay.feature.transfer.presentation.send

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.R
import com.profpay.feature.transfer.presentation.send.components.AmountField
import com.profpay.feature.transfer.presentation.send.components.ContinueButton
import com.profpay.feature.transfer.presentation.send.components.RecipientAddress
import com.profpay.feature.transfer.presentation.send.components.SendAmountPresets
import com.profpay.feature.transfer.presentation.send.components.SendTransferDetails
import com.profpay.feature.transfer.presentation.send.components.SendWarning
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.sendAssetBackdrop
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.math.BigDecimal

@Composable
fun SendScreen(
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
    header: @Composable () -> Unit,
    onCopyAddress: (String) -> Unit,
    pasteError: @Composable (Modifier, () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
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
        header()

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            AmountField(
                sumSending = amount,
                currentTokenType = token,
                balance = balance,
                onSumChange = onAmountChange,
                trxRate = rate,
                modifier = Modifier.padding(
                    start = 22.dp,
                    end = 20.dp,
                    bottom = if (compact) 9.dp else 17.dp,
                ),
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.background, RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                    .padding(horizontal = 16.dp, vertical = sectionPadding),
            ) {
                SendAmountPresets(balance, quantity, onAmountChange)
                SendWarning(warning)
                RecipientAddress(
                    title = stringResource(R.string.transfer_recipient_address),
                    addressSending = address,
                    onAddressChange = onAddressChange,
                    warningAddress = invalidAddress,
                    onCopyAddress = onCopyAddress,
                    pasteError = pasteError,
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
            ContinueButton(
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
