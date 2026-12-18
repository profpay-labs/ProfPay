package com.profpay.wallet.presentation.ui.components.custom

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun CustomQRCodeAddressBlock(
    modifier: Modifier = Modifier,
    qrBitmap: Bitmap?,
    address: String,
    balanceText: String? = null,
) {
    if (address.isEmpty() || address == "empty") return

    Column(
        modifier = modifier.clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        qrBitmap?.let {
            // Белое поле вокруг кода сохраняет контраст и в тёмной теме.
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = "QR-код адреса",
                modifier = Modifier.size(260.dp).background(Color.White, MaterialTheme.shapes.small).padding(10.dp),
            )
        }

        Text(
            text = address,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (balanceText != null) {
            Text(
                text = "Баланс  $balanceText",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}
