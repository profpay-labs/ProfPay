package com.profpay.feature.transfer.presentation.send.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.profpay.feature.transfer.R
import com.profpay.feature.transfer.presentation.model.transferShare
import com.profpay.wallet.presentation.ui.theme.inlineAction
import java.math.BigDecimal

@Composable
internal fun SendAmountPresets(
    balance: BigDecimal,
    amount: BigDecimal?,
    onAmountChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val choices = remember(balance) {
        listOf(25, 50, 75, 100).associateWith { balance.transferShare(it) }
    }

    // На маленьком остатке разные доли могут дать одну и ту же сумму.
    var lastChoice by remember(balance) { mutableIntStateOf(0) }
    val selected = when {
        amount == null || amount.signum() <= 0 -> null
        choices[lastChoice]?.compareTo(amount) == 0 -> lastChoice
        else -> choices.entries.firstOrNull { it.value.compareTo(amount) == 0 }?.key
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        choices.forEach { (percent, value) ->
            val active = selected == percent
            val enabled = value.signum() > 0
            val background = if (active) colors.primary else colors.primaryContainer
            val foreground = if (active) colors.onPrimary else colors.primary

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(
                        selected = active,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = {
                            lastChoice = percent
                            onAmountChange(value.toPlainString())
                        },
                    )
                    .heightIn(min = 48.dp)
                    .padding(vertical = 6.dp)
                    .background(background, MaterialTheme.shapes.small)
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (percent == 100) stringResource(R.string.transfer_max) else "$percent%",
                    style = MaterialTheme.typography.inlineAction,
                    color = if (enabled) foreground else colors.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        }
    }
}
