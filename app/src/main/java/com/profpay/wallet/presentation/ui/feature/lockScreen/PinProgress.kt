package com.profpay.wallet.presentation.ui.feature.lockScreen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.delay

@Composable
internal fun PinProgress(
    enteredDigits: Int,
    barWidth: Dp,
    isError: Boolean,
    onErrorReset: () -> Unit,
) {
    val shake = remember { Animatable(0f) }
    val reset = rememberUpdatedState(onErrorReset)

    LaunchedEffect(isError) {
        shake.snapTo(0f)
        if (!isError) return@LaunchedEffect

        shake.animateTo(0f, keyframes {
            durationMillis = 400
            -7f at 45
            7f at 100
            -5f at 155
            5f at 210
            -2f at 265
            2f at 320
        })
        delay(1100)
        reset.value()
    }

    val dark = MaterialTheme.colorScheme.isGraphite
    val empty = if (dark) Color(0x37C9FFF3) else Color(0x68D5E8FF)
    val active = if (isError) Color(0xFFFFAAAA) else Color.White
    val glow = if (dark) Color(0x424CFFCA) else Color(0x82BDE6FF)

    Row(
        modifier = Modifier
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = if (isError) "Ошибка ввода PIN-кода" else "Заполнено $enteredDigits из 4"
            }
            .graphicsLayer { translationX = shake.value.dp.toPx() },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        repeat(4) { index ->
            val fill = animateFloatAsState(
                targetValue = if (enteredDigits > index || isError) 1f else 0f,
                animationSpec = tween(160),
                label = "PinFill$index",
            )
            val wave = remember { Animatable(0f) }

            LaunchedEffect(enteredDigits == 4) {
                wave.snapTo(0f)
                if (enteredDigits == 4) {
                    wave.animateTo(0f, keyframes {
                        durationMillis = 225
                        0f at index * 24
                        1f at 75 + index * 24
                    })
                }
            }

            Spacer(
                Modifier.size(barWidth, 6.dp)
                    .graphicsLayer { translationY = -4.dp.toPx() * wave.value }
                    .drawWithCache {
                        val radius = CornerRadius(size.height / 2)
                        val border = Stroke(0.7.dp.toPx())

                        onDrawBehind {
                            val amount = fill.value
                            if (!isError && amount > 0f) {
                                for (i in 1..5) {
                                    val spread = i.dp.toPx()
                                    drawRoundRect(
                                        color = glow, alpha = amount * (6 - i) * 0.045f,
                                        topLeft = Offset(-spread, -spread),
                                        size = Size(size.width + spread * 2, size.height + spread * 2),
                                        cornerRadius = CornerRadius(radius.x + spread),
                                    )
                                }
                            }
                            drawRoundRect(lerp(empty, active, amount), cornerRadius = radius)
                            drawRoundRect(Color.White, cornerRadius = radius, alpha = 0.18f, style = border)
                        }
                    },
            )
        }
    }
}
