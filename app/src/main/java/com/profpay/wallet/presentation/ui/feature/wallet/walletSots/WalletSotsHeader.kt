package com.profpay.wallet.presentation.ui.feature.wallet.walletSots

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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.viewmodel.dto.TokenName

@Composable
internal fun WalletSotsHeader(
    token: TokenName,
    onTokenChange: (TokenName) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var choosing by remember { mutableStateOf(false) }

    SotHeader(
        title = "Соты",
        token = token,
        onBack = onBack,
        onChooseToken = { choosing = true },
        modifier = modifier,
    ) {
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            TokenName.entries.forEach { asset ->
                DropdownMenuItem(
                    text = { Text(asset.tokenName, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Image(painterResource(asset.paintIconId), null, Modifier.size(22.dp)) },
                    trailingIcon = {
                        if (token == asset) Icon(painterResource(R.drawable.pp_check), null)
                    },
                    onClick = {
                        choosing = false
                        onTokenChange(asset)
                    },
                )
            }
        }
    }
}

@Composable
internal fun SotHeader(
    title: String,
    token: TokenName,
    onBack: () -> Unit,
    onChooseToken: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int = token.paintIconId,
    popup: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.pp_back), "Назад", tint = Color.White)
        }
        Text(title, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium)

        ConnectionCapsule(Modifier.padding(end = 5.dp), compact = true)

        Box {
            Box(
                Modifier.clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Выбрать актив", onClick = onChooseToken)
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
                    Icon(painterResource(R.drawable.pp_down), null, Modifier.size(14.dp), tint = Color.White)
                }
            }

            popup?.invoke()
        }
    }
}
