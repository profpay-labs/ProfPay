package com.profpay.feature.wallet.presentation.address.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.sheet.DetailBottomSheet
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.core.ui.R as UiR

internal val TokenType.addressIcon: Int
    get() = when (this) {
        TokenType.USDT -> UiR.drawable.pp_ui_usdt_tether
        TokenType.TRX -> UiR.drawable.pp_ui_trx_tron
    }

@Composable
internal fun AddressDetailsSheet(
    title: String,
    address: String,
    balance: String,
    onSend: (() -> Unit)?,
    onReceive: () -> Unit,
    onDismiss: () -> Unit,
) {
    var expanded by remember(address) { mutableStateOf(false) }

    DetailBottomSheet(title, onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val reveal = if (expanded) {
                Modifier
            } else {
                Modifier.clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.wallet_address_reveal),
                ) { expanded = true }
            }

            AddressLine(
                label = stringResource(R.string.wallet_address_label),
                value = if (expanded) address else formatAddress(address),
                modifier = reveal,
                selectable = expanded,
            )
            AddressLine(stringResource(R.string.wallet_address_network), stringResource(R.string.wallet_tron_network))
            AddressLine(stringResource(R.string.wallet_address_available), balance)

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (onSend != null) {
                    SheetOption(stringResource(R.string.wallet_address_send), UiR.drawable.pp_ui_send) {
                        onDismiss()
                        onSend()
                    }
                }
                SheetOption(stringResource(R.string.wallet_address_receive), UiR.drawable.pp_ui_get) {
                    onDismiss()
                    onReceive()
                }
            }
        }
    }
}

@Composable
internal fun AddressAssetSheet(
    selected: TokenType,
    onSelect: (TokenType) -> Unit,
    onDismiss: () -> Unit,
) {
    DetailBottomSheet(stringResource(R.string.wallet_address_asset), onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            for (asset in listOf(TokenType.USDT, TokenType.TRX)) {
                SheetOption(asset.tokenName, asset.addressIcon, selected = asset == selected) {
                    onSelect(asset)
                }
            }
        }
    }
}

@Composable
private fun AddressLine(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    selectable: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography

    FlowRow(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surface)
            .then(modifier).heightIn(min = 53.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.padding(end = 8.dp), style = styles.bodyMedium, color = colors.onSurfaceVariant)
        if (selectable) {
            SelectionContainer {
                Text(value, style = styles.bodySmall, color = colors.onSurface)
            }
        } else {
            Text(value, style = styles.bodySmall, color = colors.onSurface, textAlign = TextAlign.End)
        }
    }
}

@Composable
private fun SheetOption(
    label: String,
    icon: Int,
    selected: Boolean? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = if (selected == null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    }

    Row(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surface)
            .then(interaction).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selected == null) {
            Icon(painterResource(icon), null, Modifier.size(21.dp), tint = colors.primary)
        } else {
            Image(painterResource(icon), null, Modifier.size(21.dp))
        }
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = colors.onSurface)

        if (selected == true) {
            Icon(Icons.Default.Check, null, Modifier.size(17.dp), tint = colors.primary)
        } else {
            Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
        }
    }
}
