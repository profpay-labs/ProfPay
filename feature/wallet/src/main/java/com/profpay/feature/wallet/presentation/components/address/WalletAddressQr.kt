package com.profpay.feature.wallet.presentation.components.address

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.profpay.core.ui.qrcode.generateQrCodeBitmap
import com.profpay.feature.wallet.R
import com.profpay.core.ui.R as UiR

sealed interface WalletAddressQrState {
    data object Loading : WalletAddressQrState
    data object Failed : WalletAddressQrState
    class Ready(val image: ImageBitmap) : WalletAddressQrState
}

@Composable
fun rememberWalletAddressQr(address: String): WalletAddressQrState {
    var state by remember(address) { mutableStateOf<WalletAddressQrState>(WalletAddressQrState.Loading) }

    LaunchedEffect(address) {
        // При коррекции H для обычного TRON-адреса нужно 33 модуля и по четыре модуля поля.
        val bitmap = generateQrCodeBitmap(
            text = address,
            size = 41 * 10,
            foregroundArgb = Color(0xFF0B1C39).toArgb(),
            backgroundArgb = Color.White.toArgb(),
            correction = ErrorCorrectionLevel.H,
        )

        state = if (bitmap == null) WalletAddressQrState.Failed else WalletAddressQrState.Ready(bitmap.asImageBitmap())
    }

    return state
}

@Composable
fun WalletAddressQr(image: ImageBitmap, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(27.dp)).background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = image,
            contentDescription = stringResource(R.string.wallet_address_qr_description),
            modifier = Modifier.fillMaxSize(),
            filterQuality = FilterQuality.None,
        )

        // Выделяем под знак одну и ту же долю кода при любом размере на экране.
        Box(
            modifier = Modifier.fillMaxSize(9f / 41f).background(Color.White, RoundedCornerShape(20)),
            contentAlignment = Alignment.Center,
        ) {
            Image(painterResource(UiR.drawable.pp_ui_vault), null, Modifier.fillMaxSize(0.9f))
        }
    }
}
