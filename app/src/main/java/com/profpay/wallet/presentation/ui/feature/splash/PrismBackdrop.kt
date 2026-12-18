package com.profpay.wallet.presentation.ui.feature.splash

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.PI
import kotlin.math.sin

internal fun Modifier.prismBackdrop(dark: Boolean) = drawWithCache {
    val deep = if (dark) Color(0xFF0D1519) else Color(0xFF0C2473)
    val mid = if (dark) Color(0xFF102524) else Color(0xFF1945C9)
    val light = if (dark) Color(0xFF1C493F) else Color(0xFF4576FF)
    val glow = if (dark) Color(0x3939DBAD) else Color(0x99639FFF)
    val line = if (dark) Color(0xFFABFFED) else Color(0xFFD9FAFF)
    val background = Brush.linearGradient(
        0.03f to deep, 0.53f to mid, 1f to light,
        start = Offset(-size.width * 0.115f, size.height * 0.11f),
        end = Offset(size.width * 1.115f, size.height * 0.89f),
    )

    val viewport = Size(390f, 797f)
    val halo = listOf(glow, glow.copy(alpha = 0f))
    val corner = Brush.radialGradient(halo, Offset(386f, 24f), 234f)
    val center = Brush.radialGradient(halo, Offset(199f, 335f), 124f)
    val strand = Brush.linearGradient(
        0f to line.copy(alpha = 0.04f), 0.48f to line.copy(alpha = 0.56f), 1f to line.copy(alpha = 0.04f),
        start = Offset(203f, -25f), end = Offset(386f, 268f),
    )

    val stroke = Stroke(width = 0.92f)
    val waves = List(36) { i ->
        val t = i / 35f
        val path = Path().apply {
            moveTo(129f + 4 * i, -25f)
            cubicTo(165f + 7 * i, 151f - 2.7f * i, 369f + 78 * t, 63f + 139 * t, 432f, 327f - 3.1f * i)
        }
        path to 0.26f + 0.53f * sin(PI * t).toFloat()
    }

    fun DrawScope.drawWaves(opacity: Float) {
        waves.forEach { (path, alpha) ->
            drawPath(path, strand, alpha = alpha * opacity, style = stroke)
        }
    }

    onDrawBehind {
        drawRect(background)
        scale(size.width / viewport.width, size.height / viewport.height, Offset.Zero) {
            scale(1f, 2f, Offset(386f, 24f)) { drawRect(corner, size = viewport) }
            scale(1f, 2.3f, Offset(199f, 335f)) { drawRect(center, size = viewport) }

            drawWaves(1f)
            translate(viewport.width, viewport.height) {
                scale(-1.11f, -0.8f, Offset.Zero) { drawWaves(0.53f) }
            }
        }
    }
}
