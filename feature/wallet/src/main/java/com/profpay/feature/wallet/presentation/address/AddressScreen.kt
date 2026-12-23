package com.profpay.feature.wallet.presentation.address

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.address.components.AddressAssetSheet
import com.profpay.feature.wallet.presentation.address.components.AddressBalance
import com.profpay.feature.wallet.presentation.address.components.AddressHistory
import com.profpay.feature.wallet.presentation.address.components.addressIcon
import com.profpay.feature.wallet.presentation.components.sot.WalletSotHeader
import com.profpay.feature.wallet.presentation.components.sot.sotTitle
import com.profpay.feature.wallet.presentation.history.GroupedTransactions
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import com.profpay.core.ui.R as UiR

@Composable
fun AddressScreen(
    entry: AddressWithTokensLocal?,
    cells: Map<String, WalletAddressLocal>,
    token: TokenType,
    history: GroupedTransactions?,
    onBack: () -> Unit,
    onTokenChange: (TokenType) -> Unit,
    onSend: (WalletAddressLocal) -> Unit,
    onReceive: () -> Unit,
    onDetails: (TransactionSummary) -> Unit,
    onAccept: (TransactionSummary) -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    connectionIndicator: @Composable () -> Unit = {},
    afterHeader: @Composable () -> Unit = {},
) {
    val cell = entry?.address
    val available = entry?.tokens?.firstOrNull { it.tokenName == token.tokenName }?.availableBalance
    var choosingAsset by remember { mutableStateOf(false) }
    var warnBeforeReceive by remember(cell?.id) { mutableStateOf(false) }

    BoxWithConstraints(modifier.fillMaxSize().statusBarsPadding()) {
        val minHeight = 480.dp * LocalDensity.current.fontScale.coerceAtLeast(1f) + bottomPadding
        val layout = if (this.maxHeight < minHeight) {
            Modifier.verticalScroll(rememberScrollState()).height(minHeight)
        } else {
            Modifier.fillMaxSize()
        }

        Column(layout) {
            WalletSotHeader(
                title = cell?.sotTitle() ?: stringResource(R.string.wallet_address_title),
                token = token,
                iconRes = token.addressIcon,
                onBack = onBack,
                onChooseToken = { choosingAsset = true },
                connectionIndicator = connectionIndicator,
            )

            afterHeader()

            if (cell != null) {
                AddressBalance(
                    cell = cell,
                    token = token,
                    available = available,
                    onSend = { onSend(cell) },
                    onReceive = { if (cell.isGeneralAddress) warnBeforeReceive = true else onReceive() },
                    modifier = Modifier.padding(bottom = 22.dp),
                )
            }

            CustomBottomCard(
                modifier = Modifier.weight(1f),
                modifierColumn = Modifier.padding(top = 16.dp),
            ) {
                AddressHistory(
                    groupedTransactions = history,
                    cell = cell,
                    cells = cells,
                    bottomPadding = bottomPadding,
                    onDetails = onDetails,
                    onAccept = onAccept,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    if (choosingAsset) {
        AddressAssetSheet(
            selected = token,
            onSelect = {
                choosingAsset = false
                if (it != token) onTokenChange(it)
            },
            onDismiss = { choosingAsset = false },
        )
    }

    if (warnBeforeReceive) {
        AlertDialogWidget(
            onDismissRequest = { warnBeforeReceive = false },
            onConfirmation = {
                warnBeforeReceive = false
                onReceive()
            },
            dialogTitle = stringResource(R.string.wallet_sots_main_address),
            dialogText = stringResource(R.string.wallet_sots_main_address_description),
            textConfirmButton = stringResource(R.string.wallet_sots_receive_anyway),
            textDismissButton = stringResource(UiR.string.ui_action_close),
        )
    }
}
