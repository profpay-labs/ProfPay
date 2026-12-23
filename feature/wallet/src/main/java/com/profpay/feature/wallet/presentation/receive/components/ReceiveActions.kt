package com.profpay.feature.wallet.presentation.receive.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

private val ActionShadow = Color(0x46213A61)
private val ActionShape = RoundedCornerShape(17.dp)

@Composable
internal fun ReceiveActions(
    onCopy: () -> Unit,
    onShare: () -> Unit,
    shareLabel: String = stringResource(R.string.wallet_action_share_address),
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CopyAddressButton(onCopy, Modifier.weight(1f))

        IconButton(
            onClick = onShare,
            modifier = Modifier.size(54.dp)
                .shadow(4.dp, ActionShape, ambientColor = ActionShadow, spotColor = ActionShadow)
                .background(if (colors.isGraphite) Color(0xFF2C3236) else colors.surface),
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_share), shareLabel, Modifier.size(20.dp), tint = colors.primary)
        }
    }
}

@Composable
internal fun CopyAddressButton(onCopy: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val gradient = if (colors.isGraphite) {
        Brush.linearGradient(listOf(Color(0xFFA0F7D8), Color(0xFF66DEB6)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF3C72FA), Color(0xFF184BD3)))
    }

    Row(
        modifier = modifier
            .shadow(4.dp, ActionShape, ambientColor = ActionShadow, spotColor = ActionShadow)
            .background(gradient)
            .clickable(role = Role.Button, onClick = onCopy)
            .heightIn(min = 54.dp)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(UiR.drawable.pp_ui_copy), null, Modifier.size(20.dp), tint = colors.onPrimary)
        Text(
            text = stringResource(R.string.wallet_action_copy_address),
            style = MaterialTheme.typography.compactAction,
            color = colors.onPrimary,
            textAlign = TextAlign.Center,
        )
    }
}
