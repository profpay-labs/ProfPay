package com.profpay.feature.wallet.presentation.address.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun AddressActions(
    onSend: (() -> Unit)?,
    onReceive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onSend != null) {
            AddressAction(
                text = stringResource(R.string.wallet_address_send),
                icon = UiR.drawable.pp_ui_send,
                modifier = Modifier.weight(1f),
                onClick = onSend,
            )
        }

        AddressAction(
            text = stringResource(R.string.wallet_address_receive),
            icon = UiR.drawable.pp_ui_get,
            modifier = Modifier.weight(1f),
            onClick = onReceive,
        )
    }
}

@Composable
private fun AddressAction(
    text: String,
    icon: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val primary = icon == UiR.drawable.pp_ui_send
    val fill = if (colors.isGraphite) colors.primary else Color.White
    val ink = if (colors.isGraphite) colors.onPrimary else colors.onPrimaryContainer

    Surface(
        modifier = modifier,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (primary) fill else Color.White.copy(alpha = 0.13f),
        contentColor = if (primary) ink else Color.White,
        border = if (primary) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 49.dp).padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(painterResource(icon), null, Modifier.size(19.dp))
            Text(text, style = MaterialTheme.typography.compactAction)
        }
    }
}
