package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlin.math.PI
import kotlin.math.cos

private val cells = listOf(
    Offset(0f, -17.4f), Offset(15.07f, -8.7f), Offset(15.07f, 8.7f),
    Offset(0f, 17.4f), Offset(-15.07f, 8.7f), Offset(-15.07f, -8.7f),
)
private val face = PathParser().parsePathString(
    "M-3.15-6.9H3.15Q4.02-6.9 4.52-6.08L7.52-1Q8.13 0 7.52 1L4.52 6.08Q4.02 6.9 3.15 6.9" +
        "H-3.15Q-4.02 6.9-4.52 6.08L-7.52 1Q-8.13 0-7.52-1L-4.52-6.08Q-4.02-6.9-3.15-6.9Z",
).toPath()
private val edge = PathParser().parsePathString(
    "M-7.8 0v1.25L-4 8.15H4L7.8 1.25V0L4 6.9H-4Z",
).toPath()
private val glare = PathParser().parsePathString(
    "M-7.4-.7-4.1-6.4H1.5L-3.2 4.1Z M3.3-6.15 6.15-1.7 1.6 6.3H-1.6Z",
).toPath()
private val keyhole = PathParser().parsePathString(
    "M-1.1 0.15a2.42 2.42 0 1 1 2.2 0L1.8 3Q1.9 3.48 1.32 3.48H-1.32Q-1.9 3.48-1.8 3Z",
).toPath()
private val liftEasing = CubicBezierEasing(0.39f, 0f, 0.33f, 1f)

@Composable
internal fun WalletRefreshIndicator(
    refreshing: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val cycle = if (refreshing) {
        rememberInfiniteTransition(label = "walletRefresh").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1440, easing = LinearEasing)),
            label = "cellWave",
        )
    } else null

    val indicator = if (refreshing) modifier.progressSemantics() else modifier.progressSemantics(progress)

    Spacer(
        indicator.drawWithCache {
            val ice = if (dark) Color(0xFFCFFFEE) else Color(0xFFFBFDFF)
            val tint = if (dark) Color(0xFF87F2CD) else Color(0xFFBACFFF)
            val side = if (dark) Color(0xFF38B994) else Color(0xFF77A2FF)
            val ink = if (dark) Color(0xFF114339) else Color(0xFF1441B8)
            val glass = Brush.linearGradient(listOf(ice, tint, side), Offset(-8f, -7f), Offset(8f, 7f))
            val rim = Stroke(0.7f)

            fun DrawScope.drawCell(cell: Offset, light: Float) {
                val opacity = 0.34f + 0.66f * light
                val zoom = 0.87f + 0.175f * light

                withTransform({
                    translate(cell.x, cell.y + 0.65f - 2.25f * light)
                    scale(zoom, zoom, Offset.Zero)
                }) {
                    drawPath(edge, side, alpha = opacity)
                    drawPath(face, glass, alpha = opacity)
                    drawPath(face, ice, alpha = opacity, style = rim)
                    drawPath(glare, ice, alpha = 0.3f * opacity)
                }
            }

            onDrawBehind {
                val phase = cycle?.value
                val unit = size.minDimension / 56f

                withTransform({
                    translate(center.x, center.y)
                    scale(unit, unit, Offset.Zero)
                }) {
                    cells.forEachIndexed { index, cell ->
                        // До порога соты загораются вслед за жестом, после — по часовой стрелке.
                        val light = if (phase == null) {
                            (progress * cells.size - index).coerceIn(0f, 1f)
                        } else {
                            waveLight((phase + 1f - index.toFloat() / cells.size) % 1f)
                        }
                        drawCell(cell, light)
                    }

                    val pulse = if (phase == null) 1f else 0.97f + 0.03f * cos(phase * 2 * PI).toFloat()
                    scale(1.06f * pulse, Offset.Zero) {
                        drawPath(edge, side)
                        drawPath(face, ice)
                        drawPath(keyhole, ink)
                    }
                }
            }
        },
    )
}

private fun waveLight(phase: Float): Float = when {
    phase < 0.2f -> 1f - 0.23f * liftEasing.transform(phase / 0.2f)
    phase < 0.52f -> 0.77f * (1f - liftEasing.transform((phase - 0.2f) / 0.32f))
    phase < 0.74f -> 0f
    else -> liftEasing.transform((phase - 0.74f) / 0.26f)
}
