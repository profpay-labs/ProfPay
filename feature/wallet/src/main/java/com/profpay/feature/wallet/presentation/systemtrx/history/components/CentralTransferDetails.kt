package com.profpay.feature.wallet.presentation.systemtrx.history.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.sheet.DetailBottomSheet
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val detailDate = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

@Composable
internal fun CentralTransferDetails(
    transaction: TransactionSummary,
    address: String,
    hidden: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val display = transaction.display(address, hidden)
    val outgoing = transaction.senderAddress == address
    val other = if (outgoing) transaction.receiverAddress else transaction.senderAddress
    val date = Instant.ofEpochMilli(transaction.timestamp).atZone(ZoneId.systemDefault()).format(detailDate)

    DetailBottomSheet(stringResource(R.string.central_history_details), onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painterResource(display.icon),
                contentDescription = null,
                modifier = Modifier.size(48.dp).background(display.tint.copy(alpha = 0.11f), CircleShape).padding(11.dp),
                tint = display.tint,
            )
            Text(display.title, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text(display.amount, style = MaterialTheme.typography.headlineLarge, color = display.tint)

            Column(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .background(colors.surface, RoundedCornerShape(18.dp))
                    .padding(horizontal = 15.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val side = if (outgoing) R.string.central_history_recipient else R.string.central_history_sender
                DetailLine(stringResource(side), formatAddress(other, 5))
                DetailLine(stringResource(R.string.central_history_date), date)
                DetailLine(
                    label = stringResource(R.string.central_history_network),
                    value = stringResource(R.string.wallet_tron_network),
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(17.dp),
            ) {
                Text(
                    text = stringResource(R.string.central_history_back_to_history),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(end = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
    }
}
