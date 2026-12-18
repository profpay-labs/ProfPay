package com.profpay.wallet.presentation.ui.feature.wallet.walletSystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding

@Composable
internal fun WalletCards(
    wallets: List<WalletProfileSummary>,
    currentId: Long,
    enabled: Boolean,
    onSelect: (Long) -> Unit,
    onMenu: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val margin = if (maxWidth < 340.dp) 13.dp else 18.dp

        LazyColumn(
            modifier = Modifier.widthIn(max = 556.dp).fillMaxSize(),
            contentPadding = PaddingValues(
                start = margin,
                end = margin,
                top = 22.dp,
                bottom = 22.dp + getBottomPadding().dp,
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
