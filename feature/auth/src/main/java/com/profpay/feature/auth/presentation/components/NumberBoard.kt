package com.profpay.feature.auth.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.feature.auth.R
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun NumberBoard(
    onDigit: (Int) -> Unit,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onBiometric: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val keySize = minOf(this.maxHeight * 0.216f, this.maxWidth * 0.28f).coerceIn(48.dp, 82.dp)
        val key = Modifier.size(keySize)

        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            repeat(3) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    repeat(3) { column ->
                        NumberButton(1 + row * 3 + column, onDigit, key)
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                if (onBiometric == null) {
                    Spacer(key)
                } else {
                    IconButton(onClick = onBiometric, modifier = key) {
                        Icon(
                            painterResource(R.drawable.pp_pin_finger),
                            contentDescription = stringResource(R.string.pin_unlock_with_biometric),
                            tint = if (MaterialTheme.colorScheme.isGraphite) Color(0xFFAEFFDF) else Color(0xFFCBECFF),
                        )
                    }
                }

                NumberButton(0, onDigit, key)

                IconButton(onClick = onDelete, enabled = canDelete, modifier = key) {
                    Icon(
                        painterResource(UiR.drawable.pp_ui_pin_erase),
                        contentDescription = stringResource(R.string.pin_remove_digit),
                        tint = Color.White.copy(alpha = if (canDelete) 1f else 0.28f),
                    )
                }
            }
        }
    }
}
