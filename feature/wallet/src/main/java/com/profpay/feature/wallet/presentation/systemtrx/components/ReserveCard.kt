package com.profpay.feature.wallet.presentation.systemtrx.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.card.primaryWalletCardColors
import com.profpay.feature.wallet.presentation.components.card.walletArtwork
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun ReserveCard(address: String, balance: String, onCopy: () -> Unit, modifier: Modifier = Modifier) {
    val graphite = MaterialTheme.colorScheme.isGraphite
    val colors = primaryWalletCardColors(graphite)
    val shape = RoundedCornerShape(23.dp)
    val type = MaterialTheme.typography

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(5.dp, shape, ambientColor = colors.shadow, spotColor = colors.shadow)
            .walletArtwork(
                colors = colors,
                vaultPath = stringResource(UiR.string.pp_ui_vault_path),
                vaultBounds = Rect(0.64f, 0.01f, 1f, 0.73f),
            )
            .border(1.dp, colors.edge, shape)
            .heightIn(min = 185.dp)
            .padding(start = 19.dp, end = 19.dp, top = 17.dp, bottom = 13.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.fillMaxWidth(0.68f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Image(painterResource(UiR.drawable.pp_ui_trx_tron), null, Modifier.size(21.dp))
                Text(stringResource(R.string.system_trx_balance), style = type.bodyMedium, color = colors.detail)
            }

            BasicText(
                text = buildAnnotatedString {
                    append(balance)
                    withStyle(SpanStyle(fontSize = 0.6.em)) { append(" TRX") }
                },
                style = type.displayMedium.copy(color = colors.title),
                autoSize = PreferSingleLine(maxFontSize = 32.sp),
            )

            Text(stringResource(R.string.system_trx_wallet_scope), style = type.detail, color = colors.detail)
        }

        val addressShape = RoundedCornerShape(14.dp)
        Row(
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .clip(addressShape)
                .background(if (graphite) Color(0x4D021916) else Color(0x3B061C76))
                .border(1.dp, Color.White.copy(alpha = 0.22f), addressShape)
                .clickable(
                    role = Role.Button,
                    onClickLabel = stringResource(R.string.system_trx_copy_address),
                    onClick = onCopy,
                )
                .heightIn(min = 48.dp)
                .padding(horizontal = 13.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = if (address.length > 16) address.take(8) + "…" + address.takeLast(8) else address,
                modifier = Modifier.weight(1f),
                style = type.bodyMedium.copy(color = colors.title, letterSpacing = 0.15.sp),
                autoSize = PreferSingleLine(maxFontSize = 15.sp, minFontSize = 11.sp),
            )
            Icon(
                painter = painterResource(UiR.drawable.pp_ui_copy),
                contentDescription = stringResource(R.string.system_trx_copy_address),
                modifier = Modifier.size(19.dp),
                tint = colors.title,
            )
        }
    }
}
