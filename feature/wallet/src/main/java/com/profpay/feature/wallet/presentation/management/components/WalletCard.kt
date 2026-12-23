package com.profpay.feature.wallet.presentation.management.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.card.WalletCardColors
import com.profpay.feature.wallet.presentation.components.card.walletArtwork
import com.profpay.feature.wallet.presentation.components.card.walletCardColors
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.core.ui.R as UiR

@Composable
internal fun WalletCard(
    wallet: WalletProfileSummary,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onMenu: () -> Unit,
) {
    val graphite = MaterialTheme.colorScheme.isGraphite
    val colors = walletCardColors(wallet.id, graphite)
    val shape = RoundedCornerShape(24.dp)
    val shadow = if (graphite) Color(0x66000000) else Color(0x36183685)

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth()
            .shadow(6.dp, shape, ambientColor = shadow, spotColor = shadow)
            .walletArtwork(colors, stringResource(UiR.string.pp_ui_vault_path))
            .border(1.dp, colors.edge, shape),
    ) {
        val compact = this.maxWidth < 310.dp
        val inset = if (compact) 16.dp else 20.dp

        Column(
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = if (compact) 162.dp else 177.dp)
                .semantics { this.selected = selected }
                .clickable(
                    enabled = enabled,
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.wallet_management_open),
                    onClick = onSelect,
                )
                .padding(inset),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            CardBadge(selected, colors)

            Column(
                modifier = Modifier.fillMaxWidth(0.59f).padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                BasicText(
                    text = wallet.name,
                    style = MaterialTheme.typography.headlineSmall.copy(color = colors.title),
                    autoSize = PreferSingleLine(maxFontSize = if (compact) 21.sp else 24.sp, minFontSize = 18.sp),
                )

                val address = wallet.generalAddress
                if (!address.isNullOrBlank()) {
                    Text(
                        text = if (address.length > 12) address.take(6) + "…" + address.takeLast(6) else address,
                        style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.detail,
                        letterSpacing = 0.1.sp,
                        color = colors.detail,
                    )
                }
            }
        }

        IconButton(
            onClick = onMenu,
            enabled = enabled,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 7.dp),
        ) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.wallet_management_wallet_actions, wallet.name),
                modifier = Modifier.rotate(90f),
                tint = colors.title,
            )
        }
    }
}

@Composable
private fun CardBadge(selected: Boolean, colors: WalletCardColors) {
    val badge = if (selected) {
        Modifier.background(Color.White.copy(alpha = 0.13f), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.27f), CircleShape)
            .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp)
    } else {
        Modifier
    }

    Row(
        modifier = Modifier.heightIn(min = 28.dp).then(badge),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (selected) {
            Icon(painterResource(UiR.drawable.pp_ui_check), null, Modifier.size(16.dp), tint = colors.title)
            Text(
                stringResource(R.string.wallet_management_active),
                style = MaterialTheme.typography.labelMedium,
                color = colors.title,
            )
        } else {
            Icon(painterResource(UiR.drawable.pp_ui_vault), null, Modifier.size(21.dp), tint = colors.detail)
            Text(
                stringResource(R.string.wallet_management_brand),
                style = MaterialTheme.typography.listTitle,
                color = colors.detail,
            )
        }
    }
}
