package com.profpay.feature.contract.presentation.deal.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.R as UiR

@Composable
internal fun DealField(
    label: String,
    value: String,
    onCopy: ((String) -> Unit)? = null,
    display: String = value,
) {
    val colors = MaterialTheme.colorScheme
    val copyable = value.isNotBlank() && onCopy != null
    val copy = if (copyable) {
        Modifier.clip(MaterialTheme.shapes.small)
            .clickable(onClickLabel = "Скопировать $label") { onCopy(value) }
    } else {
        Modifier
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth()
            .then(copy)
            .heightIn(min = if (copyable) 48.dp else 32.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp),
        )

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(
                text = display.ifBlank { "—" },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (copyable) {
                Icon(painterResource(UiR.drawable.pp_ui_copy), null, Modifier.size(17.dp), tint = colors.primary)
            }
        }
    }
}

@Composable
internal fun DealAddress(label: String, address: String, onCopy: (String) -> Unit) {
    val display = if (address.length > 12) "${address.take(5)}…${address.takeLast(5)}" else address
    DealField(label, address, onCopy, display)
}
