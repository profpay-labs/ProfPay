package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal fun sendAssetBaseColor(dark: Boolean): Color =
    if (dark) Color(0xFF0D2B2B) else Color(0xFF143AAF)

internal fun Modifier.sendAssetBackdrop(dark: Boolean) = drawWithCache {
    val deep = sendAssetBaseColor(dark)
    val mid = if (dark) Color(0xFF104C42) else Color(0xFF1D50D7)
    val light = if (dark) Color(0xFF48B392) else Color(0xFF659AFF)
    val line = if (dark) Color(0xFF87FFE2) else Color(0xFFB4EDFF)

    val base = Brush.linearGradient(0f to deep, 0.56f to mid, 1f to deep)
    val glow = Brush.radialGradient(
        colors = listOf(light, light.copy(alpha = 0f)),
        center = Offset(size.width * 0.85f, -size.height * 0.05f),
        radius = size.width * 0.75f,
    )
    val lines = Brush.verticalGradient(listOf(line, line.copy(alpha = 0f)), endY = size.height * 0.73f)
    val stroke = Stroke(width = 0.76.dp.toPx())

    val x = size.width * 1.1f / 390
    val y = size.height * 0.92f / 260
    val left = -size.width * 0.09f
    val top = -size.height * 0.19f

    val waves = List(33) { i ->
        val t = i / 32f
        Path().apply {
            moveTo(left + (118 + 188 * t) * x, top - 12 * y)
            cubicTo(
                left + (360 + 150 * t) * x, top + (9 + 86 * t) * y,
                left + (189 + 109 * t) * x, top + (94 + 4 * t) * y,
                left + 420 * x, top + (159 + 126 * t) * y,
            )
        }
    }

    onDrawBehind {
        drawRect(base)
        drawRect(glow)
        waves.forEachIndexed { index, path ->
            drawPath(path, lines, alpha = 0.04f + 0.009f * index, style = stroke)
        }
    }
}
