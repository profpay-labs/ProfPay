package com.profpay.wallet.presentation.ui.feature.smartList.smartCard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.viewmodel.smartcontract.DealCardState
import com.profpay.wallet.presentation.viewmodel.smartcontract.SmartContractButtonType

@Composable
internal fun DealActions(card: DealCardState, onAction: (SmartContractButtonType) -> Unit) {
    val reject = card.reject
    val accept = card.accept
    if (accept == null && reject == null) return

    val spacing = if (card.showFeeNotice) 12.dp else 8.dp

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = spacing)) {
        if (maxWidth.value / LocalDensity.current.fontScale < 280f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (accept != null) DealAction(accept, true, Modifier.fillMaxWidth(), onAction)
                if (reject != null) DealAction(reject, false, Modifier.fillMaxWidth(), onAction)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (reject != null) DealAction(reject, false, Modifier.weight(1f), onAction)
                if (accept != null) DealAction(accept, true, Modifier.weight(1f), onAction)
            }
        }
    }
}

@Composable
private fun DealAction(
    title: String,
    accept: Boolean,
    modifier: Modifier,
    onAction: (SmartContractButtonType) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (accept) SmartContractButtonType.ACCEPT else SmartContractButtonType.REJECT

    Surface(
        modifier = modifier,
        onClick = { onAction(action) },
        color = if (accept) colors.primary else colors.error.copy(alpha = 0.09f),
        contentColor = if (accept) colors.onPrimary else colors.error,
        shape = MaterialTheme.shapes.medium,
    ) {
        Text(
            text = title,
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp, vertical = 14.dp),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}
