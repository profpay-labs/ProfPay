package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R

@Composable
internal fun ActionsRowWalletAddressFeature(
    onSend: (() -> Unit)?,
    onReceive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (onSend != null) {
            ActionCardWalletAddressFeature(
                text = "Отправить",
                icon = R.drawable.pp_send,
                modifier = Modifier.weight(1f),
                onClick = onSend,
            )
        }

        ActionCardWalletAddressFeature(
            text = "Пополнить",
            icon = R.drawable.pp_get,
            modifier = Modifier.weight(1f),
            onClick = onReceive,
        )
    }
}
