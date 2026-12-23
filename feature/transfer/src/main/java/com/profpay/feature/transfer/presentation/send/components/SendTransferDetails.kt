package com.profpay.feature.transfer.presentation.send.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.detail
import java.math.BigDecimal
import com.profpay.core.ui.R as UiR

@Composable
internal fun SendTransferDetails(
    token: TokenType,
    amount: BigDecimal?,
    estimating: Boolean,
    commission: BigDecimal?,
    modifier: Modifier = Modifier,
) {
    val fee = when {
        estimating -> stringResource(R.string.transfer_fee_loading)
        commission != null -> "${commission.feeAmount()} TRX"
        else -> "—"
    }
    val total = amount?.takeIf { it.signum() > 0 }
    val usdt = token == TokenType.USDT

    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compactScreenHeight) 6.dp else 9.dp)) {
        Text(
            text = stringResource(R.string.transfer_details),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 3.dp),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                .padding(horizontal = 16.dp, vertical = 3.dp),
        ) {
            TransferDetail(UiR.drawable.pp_ui_smart, stringResource(R.string.transfer_network), if (usdt) "TRON · TRC-20" else "TRON")
            HorizontalDivider()
            TransferDetail(UiR.drawable.pp_ui_power, stringResource(R.string.transfer_fee), fee)
            HorizontalDivider()
            TransferDetail(
                icon = UiR.drawable.pp_ui_get,
                label = if (usdt) stringResource(R.string.transfer_received) else stringResource(R.string.transfer_before_fee),
                value = total?.let { "${it.tokenAmount()} ${token.shortName}" } ?: "—",
                highlighted = total != null,
            )
        }
    }
}

@Composable
private fun TransferDetail(
    @DrawableRes icon: Int,
    label: String,
    value: String,
    highlighted: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val compact = compactScreenHeight

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 32.dp else 46.dp)
            .padding(vertical = if (compact) 5.dp else 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Row(
            modifier = Modifier.padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), null, Modifier.size(17.dp), tint = colors.primary)
            Text(label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.detail)
        }
        Text(
            text = value,
            color = if (highlighted) colors.primary else colors.onSurface,
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
