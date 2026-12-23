package com.profpay.feature.wallet.presentation.sots.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.sot.WalletSotHeader
import com.profpay.feature.wallet.presentation.components.sot.sotAssetIcon
import com.profpay.core.ui.R as UiR

@Composable
internal fun SotsHeader(
    token: TokenType,
    onTokenChange: (TokenType) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    connectionIndicator: @Composable () -> Unit = {},
) {
    var choosing by remember { mutableStateOf(false) }

    WalletSotHeader(
        title = stringResource(R.string.wallet_sots_title),
        token = token,
        onBack = onBack,
        onChooseToken = { choosing = true },
        modifier = modifier,
        connectionIndicator = connectionIndicator,
    ) {
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            TokenType.entries.forEach { asset ->
                DropdownMenuItem(
                    text = { Text(asset.tokenName, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Image(painterResource(asset.sotAssetIcon), null, Modifier.size(22.dp)) },
                    trailingIcon = {
                        if (token == asset) Icon(painterResource(UiR.drawable.pp_ui_check), null)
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
