package com.profpay.feature.wallet.presentation.components.sot

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R
import com.profpay.core.ui.R as UiR

@Composable
fun WalletSotHeader(
    title: String,
    token: TokenType,
    onBack: () -> Unit,
    onChooseToken: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int = token.sotAssetIcon,
    connectionIndicator: @Composable () -> Unit = {},
    popup: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(UiR.drawable.pp_ui_back),
                contentDescription = stringResource(R.string.wallet_action_back),
                tint = Color.White,
            )
        }
        Text(title, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)

        connectionIndicator()

        Box {
            Box(
                Modifier.clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.wallet_sots_choose_asset),
                        onClick = onChooseToken,
                    )
                    .heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.background(Color.White.copy(alpha = 0.13f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                        .padding(start = 6.dp, end = 9.dp, top = 6.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painterResource(iconRes), null, Modifier.size(19.dp))
                    Text(token.tokenName, color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Icon(painterResource(UiR.drawable.pp_ui_down), null, Modifier.size(14.dp), tint = Color.White)
                }
            }

            popup?.invoke()
        }
    }
}

internal val TokenType.sotAssetIcon: Int
    get() = when (this) {
        TokenType.TRX -> UiR.drawable.pp_ui_trx_tron
        TokenType.USDT -> UiR.drawable.pp_ui_usdt_tron
    }
