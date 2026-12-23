package com.profpay.wallet.presentation.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Modifier.walletBackdrop(headerHeight: Dp = 144.dp, offline: Boolean = false): Modifier {
    val tint = animateFloatAsState(if (offline) 1f else 0f, tween(420), label = "Связь в кошельке")
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite

    return drawWithCache {
        val width = size.width
        val height = headerHeight.toPx().coerceAtMost(size.height)
        val stops = if (dark) {
            listOf(Color(0xFF101519), Color(0xFF142025), Color(0xFF1D3836))
        } else {
            listOf(Color(0xFF102978), Color(0xFF1943C3), Color(0xFF426BFF))
        }
        val gradient = Brush.linearGradient(stops, end = Offset(width, height))
        val glowColor = if (dark) Color(0x32469981) else Color(0x995B8BFF)
        val glow = Brush.radialGradient(
            listOf(glowColor, Color.Transparent),
            center = Offset(width, 0f),
            radius = width * 0.75f,
        )

        val x = width / 390f
        val y = height / 340f
        val stroke = Stroke(width = 0.85.dp.toPx())
        val lines = List(36) { index ->
            val t = index / 35f
            val path = Path().apply {
                moveTo((123 + 165 * t) * x, -20 * y)
                cubicTo(
                    (365 + 138 * t) * x, (21 + 73 * t) * y,
                    (162 + 100 * t) * x, (131 + 101 * t) * y,
                    422 * x, (172 + 132 * t) * y,
                )
            }
            val color = if (dark) {
                colors.primary.copy(alpha = 0.05f + 0.20f * t)
            } else {
                Color(0xFFADF4FF).copy(alpha = 0.09f + 0.26f * t)
            }
            path to Brush.horizontalGradient(listOf(Color.Transparent, color), width * 0.48f, width)
        }

        val dusk = Brush.linearGradient(
            if (dark) listOf(Color(0xFF10191D), Color(0xFF183533), Color(0xFF24544A))
            else listOf(Color(0xFF142356), Color(0xFF303D92), Color(0xFF5965C4)),
            end = Offset(width, height),
        )
        val amber = Brush.radialGradient(
            listOf(if (dark) Color(0x5FECAC55) else Color(0x99FFA36D), Color.Transparent),
            center = Offset(width, height * .48f),
            radius = width * .46f,
        )

        onDrawBehind {
            drawRect(gradient)
            drawRect(glow)
            if (tint.value > 0) {
                drawRect(dusk, alpha = tint.value)
                drawRect(amber, alpha = tint.value)
            }

            lines.forEach { (path, brush) -> drawPath(path, brush, style = stroke) }
        }
    }
}
