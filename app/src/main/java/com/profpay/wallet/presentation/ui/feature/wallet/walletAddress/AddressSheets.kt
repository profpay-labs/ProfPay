package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.viewmodel.dto.TokenName

internal val TokenName.addressIcon: Int
    get() = if (this == TokenName.USDT) R.drawable.usdt_tether else paintIconId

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

    AddressSheet(title, onDismiss) {
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val reveal = if (expanded) Modifier else {
                Modifier.clickable(role = Role.Button, onClickLabel = "Показать полный адрес") { expanded = true }
            }
            AddressLine("Адрес", if (expanded) address else formatAddress(address), reveal, selectable = expanded)
            AddressLine("Сеть", "TRON")
            AddressLine("Доступно", balance)

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (onSend != null) {
                    SheetOption("Отправить", R.drawable.pp_send) {
                        onDismiss()
                        onSend()
                    }
                }
                SheetOption("Пополнить", R.drawable.pp_get) {
                    onDismiss()
                    onReceive()
                }
            }
        }
    }
}

@Composable
internal fun AddressAssetSheet(
    selected: TokenName,
    onSelect: (TokenName) -> Unit,
    onDismiss: () -> Unit,
) {
    AddressSheet("Актив", onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            for (asset in listOf(TokenName.USDT, TokenName.TRX)) {
                SheetOption(asset.tokenName, asset.addressIcon, selected = asset == selected) {
                    onSelect(asset)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddressSheet(
    title: String,
    onDismiss: () -> Unit,
    securePolicy: SecureFlagPolicy = SecureFlagPolicy.Inherit,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        properties = ModalBottomSheetDefaults.properties(securePolicy = securePolicy),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.background,
        scrimColor = Color(0x94020B25),
        dragHandle = null,
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(top = 10.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                    Icon(painterResource(R.drawable.pp_close), "Закрыть", Modifier.size(24.dp), tint = colors.onSurfaceVariant)
                }
            }

            content()
        }
    }
}

@Composable
private fun AddressLine(
    label: String,
    value: String,
    interaction: Modifier = Modifier,
    selectable: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography

    FlowRow(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(colors.surface)
            .then(interaction).heightIn(min = 53.dp).padding(horizontal = 14.dp, vertical = 12.dp),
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
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = colors.onSurface)

        if (selected == true) {
            Icon(Icons.Default.Check, null, Modifier.size(17.dp), tint = colors.primary)
        } else {
            Icon(painterResource(R.drawable.pp_right), null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
        }
    }
}
