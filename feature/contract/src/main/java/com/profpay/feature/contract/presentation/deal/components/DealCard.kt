package com.profpay.feature.contract.presentation.deal.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.profpay.domain.contract.model.Deal
import com.profpay.feature.contract.presentation.deal.DealCardState
import com.profpay.feature.contract.presentation.deal.DealDetailsSheet
import com.profpay.feature.contract.presentation.deal.SmartContractButtonType

@Composable
internal fun DealCard(
    index: Int,
    card: DealCardState,
    onCopy: (String) -> Unit,
    onExplorer: (String) -> Unit,
    onAction: (SmartContractButtonType, Deal) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDetails by rememberSaveable(card.deal.dealId) { mutableStateOf(false) }

    DealCardContent(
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
