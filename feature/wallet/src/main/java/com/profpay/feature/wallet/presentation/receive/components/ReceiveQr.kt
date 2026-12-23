package com.profpay.feature.wallet.presentation.receive.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.sot.sotFacePath
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.components.address.WalletAddressQr
import com.profpay.feature.wallet.presentation.components.address.WalletAddressQrState
import com.profpay.wallet.presentation.ui.theme.isGraphite

private val face = sotFacePath()

@Composable
internal fun ReceiveQr(qr: WalletAddressQrState, onZoom: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.receiveContours(MaterialTheme.colorScheme.isGraphite),
        contentAlignment = Alignment.Center,
    ) {
        when (qr) {
            WalletAddressQrState.Loading -> CircularProgressIndicator(color = Color.White)
            WalletAddressQrState.Failed -> Text(stringResource(R.string.wallet_address_qr_failed), color = Color.White)
            is WalletAddressQrState.Ready -> {
                Box(
                    Modifier.fillMaxSize().graphicsLayer(scaleX = 1.055f, scaleY = 1.055f)
                        .border(1.dp, Color.White.copy(alpha = 0.27f), RoundedCornerShape(35.dp))
                        .background(Color.White.copy(alpha = 0.13f), RoundedCornerShape(35.dp)),
                )
                WalletAddressQr(
                    image = qr.image,
                    modifier = Modifier.fillMaxSize().shadow(16.dp, RoundedCornerShape(27.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = stringResource(R.string.wallet_receive_expand_qr),
                            onClick = onZoom,
                        ),
                )
            }
        }
    }
}

private fun Modifier.receiveContours(dark: Boolean) = drawWithCache {
    val light = if (dark) Color(0xFF286455) else Color(0xFF537FFF)
    val glow = Brush.radialGradient(listOf(light, Color.Transparent), size.center, size.width * 0.84f)
    val scale = size.width / 287f
    val stroke = Stroke(width = 0.215f)
    val fade = Brush.verticalGradient(
        0f to Color.Transparent, 0.23f to Color.White,
        0.77f to Color.White, 1f to Color.Transparent,
        startY = -7f, endY = 123f,
    )

    onDrawBehind {
        drawCircle(glow, radius = size.width * 0.84f)
        repeat(24) { i ->
            rotate(i * 0.94f - 10f) {
                val factor = (2.67f + i * 0.068f) * scale
                translate(center.x - 66 * factor, center.y - 58 * factor) {
                    scale(factor, pivot = Offset.Zero) {
                        drawPath(face, fade, alpha = 0.32f - i * 0.01f, style = stroke)
                    }
                }
            }
        }
    }
}
