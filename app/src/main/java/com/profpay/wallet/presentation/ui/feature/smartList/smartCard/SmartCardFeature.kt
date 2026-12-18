package com.profpay.wallet.presentation.ui.feature.smartList.smartCard

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.profpay.domain.contract.model.Deal
import com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets.DealDetailsSheet
import com.profpay.wallet.presentation.viewmodel.smartcontract.DealCardState
import com.profpay.wallet.presentation.viewmodel.smartcontract.SmartContractButtonType

@Composable
internal fun SmartCardFeature(
    index: Int,
    card: DealCardState,
    onCopy: (String) -> Unit,
    onExplorer: (String) -> Unit,
    onAction: (SmartContractButtonType, Deal) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDetails by rememberSaveable(card.deal.dealId) { mutableStateOf(false) }

    SmartCardWidget(
        index = index,
        card = card,
        onDetails = { showDetails = true },
        onCopy = onCopy,
        onExplorer = onExplorer,
        onAction = { onAction(it, card.deal) },
        modifier = modifier,
    )

    if (showDetails) {
        DealDetailsSheet(card.deal, onCopy, onDismiss = { showDetails = false })
    }
}
