package com.profpay.feature.wallet.presentation.systemtrx.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.ui.components.sheet.DetailBottomSheet
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.address.WalletAddressQr
import com.profpay.feature.wallet.presentation.components.address.WalletAddressQrState
import com.profpay.feature.wallet.presentation.components.address.WalletAddressText
import com.profpay.feature.wallet.presentation.components.address.rememberWalletAddressQr
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun SystemTrxInfoSheet(onDismiss: () -> Unit) {
    DetailBottomSheet(stringResource(R.string.system_trx_title), onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.system_trx_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SystemTrxPurposes()

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(R.string.wallet_action_understood), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
internal fun SystemAddressSheet(
    address: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val qr = rememberWalletAddressQr(address)

    DetailBottomSheet(stringResource(R.string.system_trx_address_title), onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Box(Modifier.widthIn(max = 295.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                when (qr) {
                    WalletAddressQrState.Loading -> CircularProgressIndicator()
                    WalletAddressQrState.Failed -> Text(
                        text = stringResource(R.string.wallet_address_qr_failed),
                        color = MaterialTheme.colorScheme.error,
                    )
                    is WalletAddressQrState.Ready -> WalletAddressQr(qr.image, Modifier.matchParentSize())
                }
            }

            WalletAddressText(address)
            AddressActions(stringResource(R.string.system_trx_copy), UiR.drawable.pp_ui_copy, onCopy, onShare)
        }
    }
}

@Composable
internal fun AddressActions(
    primaryLabel: String,
    @DrawableRes primaryIcon: Int,
    onPrimary: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val gradient = if (colors.isGraphite) {
        Brush.linearGradient(listOf(Color(0xFFA0F7D8), Color(0xFF66DEB6)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF3C72FA), Color(0xFF184BD3)))
    }
    val shape = RoundedCornerShape(16.dp)

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AddressAction(
            label = primaryLabel,
            icon = primaryIcon,
            onClick = onPrimary,
            tint = colors.onPrimary,
            modifier = Modifier.weight(1f).clip(shape).background(gradient),
        )
        AddressAction(
            label = stringResource(R.string.system_trx_share),
            icon = UiR.drawable.pp_ui_share,
            onClick = onShare,
            tint = colors.primary,
            modifier = Modifier.weight(1f).clip(shape).background(colors.primaryContainer),
        )
    }
}

@Composable
private fun AddressAction(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    tint: Color,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 50.dp)
            .padding(vertical = 8.dp, horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(icon), null, Modifier.size(19.dp), tint)
        BasicText(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(color = tint, textAlign = TextAlign.Center),
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 15.sp),
            maxLines = 1,
        )
    }
}
