package com.profpay.feature.auth.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.profpay.feature.auth.R
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun PinHive(size: Dp, complete: Boolean, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val lift = animateFloatAsState(
        targetValue = if (complete) 1f else 0f,
        animationSpec = tween(220),
        label = "PinLockLift",
    )

    // У слоёв общий центр. Поля вокруг сот оставлены под мягкую тень.
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            painterResource(if (dark) R.drawable.pin_hive_mint else R.drawable.pin_hive_blue),
            contentDescription = null,
            modifier = Modifier.requiredSize(size * (300f / 226f)),
        )

        Image(
            painterResource(if (dark) R.drawable.pin_lock_mint else R.drawable.pin_lock_blue),
            contentDescription = null,
            modifier = Modifier.size(size * (132f / 226f)).graphicsLayer {
                translationY = -this.size.height * 0.075f * lift.value
            },
        )
    }
}

internal fun Modifier.pinBackdrop(dark: Boolean) = drawWithCache {
    val deep = if (dark) Color(0xFF0C1619) else Color(0xFF0C277D)
    val mid = if (dark) Color(0xFF123732) else Color(0xFF184ACC)
    val flare = if (dark) Color(0xFF3BA086) else Color(0xFF6198FF)
    val lower = if (dark) Color(0xFF134237) else Color(0xFF3860D3)
    val line = if (dark) Color(0xFF9AFFE6) else Color(0xFFBBEBFF)
    val background = Brush.linearGradient(
        0f to deep, 0.46f to mid, 1f to deep,
        start = Offset(-0.19f * size.width, 0.055f * size.height),
        end = Offset(1.19f * size.width, 0.945f * size.height),
    )

    // Сетка строится в координатах макета, градиенты и пути кэшируются до смены размера.
    val viewport = Size(390f, 802f)
    val topGlow = Brush.radialGradient(listOf(flare, flare.copy(alpha = 0f)), Offset(386f, 56f), 354f)
    val bottomGlow = Brush.radialGradient(listOf(lower, lower.copy(alpha = 0f)), Offset(-58f, 810f), 272f)
    val strand = Brush.verticalGradient(
        0.28f to line, 0.61f to line.copy(alpha = 0.27f), 1f to line.copy(alpha = 0.6f),
        endY = 802f,
    )
    val stroke = Stroke(width = 0.66f)
    val paths = List(36) { i ->
        Path().apply {
            moveTo(60f + 9 * i, -35f)
            cubicTo(249f + 8 * i, 107f, 410f - 3 * i, 22f, 420f - 3 * i, 167f)
            cubicTo(430f - 3 * i, 312f, 464f - 3 * i, 323f - 2 * i, 382f + 2 * i, 340f + 3 * i)
            cubicTo(216f + 5 * i, 368f + 6 * i, -140f + 6 * i, 208f + 7 * i, -34f, 755f + 5 * i)
        }
    }

    onDrawBehind {
        drawRect(background)
        scale(size.width / viewport.width, size.height / viewport.height, pivot = Offset.Zero) {
            drawRect(topGlow, size = viewport)
            drawRect(bottomGlow, size = viewport)

            paths.forEachIndexed { index, path ->
                drawPath(path, strand, alpha = 0.56f * (0.15f + 0.014f * index), style = stroke)
            }
        }
    }
}
