package com.profpay.feature.wallet.presentation.systemtrx.history.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.detail

@Composable
internal fun CentralTransferRow(
    transaction: TransactionSummary,
    address: String,
    hidden: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val display = transaction.display(address, hidden)
    val colors = MaterialTheme.colorScheme
    val tint = display.tint

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.central_history_details),
                onClick = onClick,
            )
            .heightIn(min = 50.dp)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier.size(26.dp).background(tint.copy(alpha = 0.11f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(display.icon), null, Modifier.size(15.dp), tint = tint)
        }

        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = display.route,
                modifier = Modifier.padding(end = 6.dp),
                style = MaterialTheme.typography.detail,
                color = colors.onSurfaceVariant,
            )
            Text(display.amount, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
        }
    }
}
