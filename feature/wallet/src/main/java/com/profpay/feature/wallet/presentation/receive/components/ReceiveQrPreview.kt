package com.profpay.feature.wallet.presentation.receive.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.profpay.core.ui.components.sheet.DetailBottomSheet
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.address.WalletAddressQr
import com.profpay.feature.wallet.presentation.components.address.WalletAddressText
import com.profpay.core.ui.R as UiR

@Composable
private fun PreviewTitle(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(UiR.drawable.pp_ui_trx_tron), null, Modifier.size(21.dp))
        Text(
            text = stringResource(R.string.wallet_receive_preview_title, title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
internal fun ReceiveShareSheet(
    image: ImageBitmap,
    title: String,
    address: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    DetailBottomSheet(stringResource(R.string.wallet_action_share_address), onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PreviewTitle(title)

            Box(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(24.dp))
                    .padding(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                WalletAddressQr(image, Modifier.widthIn(max = 288.dp).fillMaxWidth().aspectRatio(1f))
            }

            WalletAddressText(address)
            ReceiveActions(onCopy, onShare, shareLabel = stringResource(R.string.wallet_receive_share_app))
        }
    }
}

@Composable
internal fun ExpandedQr(
    image: ImageBitmap,
    title: String,
    address: String,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 12.dp),
        ) {
            val side = minOf(this.maxWidth, (this.maxHeight - 242.dp).coerceAtLeast(190.dp), 480.dp)

            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = this.maxHeight)
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.wallet_receive_qr_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    IconButton(onClick = onClose) {
                        Icon(painterResource(UiR.drawable.pp_ui_close), stringResource(UiR.string.ui_action_close), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Column(
                    modifier = Modifier.padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    PreviewTitle(title)
                    WalletAddressQr(
                        image = image,
                        modifier = Modifier.size(side).clip(RoundedCornerShape(27.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = stringResource(R.string.wallet_receive_collapse_qr),
                                onClick = onClose,
                            ),
                    )
                    WalletAddressText(address, Modifier.padding(top = 12.dp))
                }

                CopyAddressButton(onCopy, Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 6.dp))
            }
        }
    }
}
