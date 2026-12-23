package com.profpay.feature.wallet.presentation.management.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.core.ui.R as UiR

@Composable
internal fun WalletCards(
    wallets: List<WalletProfileSummary>,
    currentId: Long,
    enabled: Boolean,
    bottomPadding: Dp,
    onSelect: (Long) -> Unit,
    onMenu: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val margin = if (this.maxWidth < 340.dp) 13.dp else 18.dp

        LazyColumn(
            modifier = Modifier.widthIn(max = 556.dp).fillMaxSize(),
            contentPadding = PaddingValues(
                start = margin,
                end = margin,
                top = 22.dp,
                bottom = 22.dp + bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(wallets, key = { it.id }) { wallet ->
                WalletCard(
                    wallet = wallet,
                    selected = wallet.id == currentId,
                    enabled = enabled,
                    onSelect = { onSelect(wallet.id) },
                    onMenu = { onMenu(wallet.id) },
                )
            }

            item(key = "add") {
                AddWalletButton(enabled, onAdd)
            }
        }
    }
}

@Composable
private fun AddWalletButton(enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shadow = colors.scrim.copy(alpha = 0.18f)

    Row(
        modifier = Modifier.fillMaxWidth()
            .shadow(4.dp, RoundedCornerShape(21.dp), ambientColor = shadow, spotColor = shadow)
            .background(colors.surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Box(
            modifier = Modifier.size(44.dp).background(colors.primaryContainer, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, null, Modifier.size(24.dp), tint = colors.primary)
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = stringResource(R.string.wallet_management_add),
                style = MaterialTheme.typography.titleSmall,
                color = colors.onBackground,
            )
            Text(
                text = stringResource(R.string.wallet_management_add_description),
                style = MaterialTheme.typography.detail,
                color = colors.onSurfaceVariant,
            )
        }

        Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(19.dp), tint = colors.onSurfaceVariant)
    }
}
