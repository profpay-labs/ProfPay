package com.profpay.wallet.presentation.ui.feature.wallet.receiveFromWalletSots

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.profpay.core.ui.qrcode.generateQrCodeBitmap
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.receiveContours
import com.profpay.wallet.presentation.ui.theme.isGraphite

internal sealed interface ReceiveQrState {
    data object Loading : ReceiveQrState
    data object Failed : ReceiveQrState
    class Ready(val image: ImageBitmap) : ReceiveQrState
}

@Composable
internal fun rememberReceiveQr(address: String): ReceiveQrState {
    var state by remember(address) { mutableStateOf<ReceiveQrState>(ReceiveQrState.Loading) }

    LaunchedEffect(address) {
        // При коррекции H для обычного TRON-адреса нужно 33 модуля и по четыре модуля поля.
        val bitmap = generateQrCodeBitmap(
            text = address,
            size = 41 * 10,
            foregroundArgb = Color(0xFF0B1C39).toArgb(),
            backgroundArgb = Color.White.toArgb(),
            correction = ErrorCorrectionLevel.H,
        )

        state = if (bitmap == null) ReceiveQrState.Failed else ReceiveQrState.Ready(bitmap.asImageBitmap())
    }

    return state
}

@Composable
internal fun ReceiveQr(qr: ReceiveQrState, onZoom: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.receiveContours(MaterialTheme.colorScheme.isGraphite),
        contentAlignment = Alignment.Center,
    ) {
        when (qr) {
            ReceiveQrState.Loading -> CircularProgressIndicator(color = Color.White)
            ReceiveQrState.Failed -> Text("Не удалось создать QR-код", color = Color.White)
            is ReceiveQrState.Ready -> {
                Box(
                    Modifier.fillMaxSize().graphicsLayer(scaleX = 1.055f, scaleY = 1.055f)
                        .border(1.dp, Color.White.copy(alpha = 0.27f), RoundedCornerShape(35.dp))
                        .background(Color.White.copy(alpha = 0.13f), RoundedCornerShape(35.dp)),
                )
                VaultCode(
                    image = qr.image,
                    modifier = Modifier.fillMaxSize().shadow(16.dp, RoundedCornerShape(27.dp))
                        .clickable(role = Role.Button, onClickLabel = "Увеличить QR-код", onClick = onZoom),
                )
            }
        }
    }
}

@Composable
internal fun VaultCode(image: ImageBitmap, modifier: Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(27.dp)).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = image,
            contentDescription = "QR-код адреса",
            modifier = Modifier.fillMaxSize(),
            filterQuality = FilterQuality.None,
        )

        // Выделяем под знак одну и ту же долю кода при любом размере на экране.
        Box(
            modifier = Modifier.fillMaxSize(9f / 41f).background(Color.White, RoundedCornerShape(20)),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(R.drawable.pp_vault), null, Modifier.fillMaxSize(0.9f))
        }
    }
}

@Composable
private fun PreviewTitle(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(R.drawable.trx_tron), null, Modifier.size(21.dp))
        Text(
            text = "TRON · $title",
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
    AddressSheet("Поделиться адресом", onDismiss) {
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
                VaultCode(image, Modifier.widthIn(max = 288.dp).fillMaxWidth().aspectRatio(1f))
            }

            ReceiveAddress(address)
            ReceiveActions(onCopy, onShare, shareLabel = "Поделиться через приложение")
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
            val side = minOf(maxWidth, (maxHeight - 242.dp).coerceAtLeast(190.dp), 480.dp)

            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "QR-код",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.pp_close), "Закрыть", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Column(
                    modifier = Modifier.padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    PreviewTitle(title)
                    VaultCode(
                        image = image,
                        modifier = Modifier.size(side).clip(RoundedCornerShape(27.dp))
                            .clickable(role = Role.Button, onClickLabel = "Свернуть QR-код", onClick = onClose),
                    )
                    ReceiveAddress(address, Modifier.padding(top = 12.dp))
                }

                CopyAddressButton(onCopy, Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 6.dp))
            }
        }
    }
}
