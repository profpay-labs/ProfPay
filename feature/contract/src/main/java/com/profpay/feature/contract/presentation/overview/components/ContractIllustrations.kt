package com.profpay.feature.contract.presentation.overview.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite

private fun path(data: String) = PathParser().parsePathString(data).toPath()

@Composable
internal fun ContractLayers(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite

    Spacer(
        modifier.aspectRatio(124f / 116f).drawWithCache {
            val light = if (dark) Color(0xFFCAFFEB) else Color(0xFFF9FDFF)
            val tint = if (dark) Color(0xFF4ACAA5) else Color(0xFF8EB9FF)
            val edge = if (dark) Color(0xA1B0FFE7) else Color(0xBBE1EFFF)
            val face = Brush.linearGradient(
                listOf(light.copy(alpha = 0.9f), tint.copy(alpha = 0.32f)),
                Offset(11f, 10f), Offset(113f, 40f),
            )
            val side = Brush.linearGradient(
                listOf(tint.copy(alpha = 0.55f), light.copy(alpha = 0.84f)),
                Offset(11f, 33f), Offset(113f, 41f),
            )

            val base = path("M11 33v8c0 3 2 5 5 6l41 22q5 3 10 0l41-22c4-2 5-4 5-7v-7L62 57Z")
            val left = path("M11 33v8q0 4 5 6l41 22 5 1V60Z")
            val top = path("M15 27 56 6q6-3 12 0l41 21c6 3.2 6 8.8 0 12L68 60q-6 3-12 0L15 39c-6-3.2-6-8.8 0-12Z")
            val inset = path("M20 31 58 11q4-2 8 0l38 20q4 2 0 4L66 55q-4 2-8 0L20 35q-4-2 0-4Z")
            val logo = path("M39 32 64 18l15 2-7 24Z M39 32l23-1 17-11m-17 11 2-13m-2 13 10 13")

            val levels = floatArrayOf(1f, 0.66f, 0.34f)
            val outline = Stroke(1.15f, join = StrokeJoin.Round)
            val logoStroke = Stroke(2.15f, join = StrokeJoin.Round)

            onDrawBehind {
                scale(size.width / 124f, pivot = Offset.Zero) {
                    for (level in 2 downTo 0) {
                        val opacity = levels[level]
                        translate(top = 3f + 17f * level) {
                            drawPath(base, side, opacity)
                            drawPath(base, edge, opacity, style = outline)
                            drawPath(left, tint, opacity * 0.32f)
                            drawPath(top, face, opacity)
                            drawPath(top, edge, opacity, style = outline)
                            drawPath(inset, edge, opacity * 0.54f, style = outline)
                        }
                    }
                    translate(top = 3f) { drawPath(logo, Color.White, style = logoStroke) }
                }
            }
        },
    )
}

@Composable
internal fun DealPlane(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite

    Spacer(
        modifier.aspectRatio(240f / 110f).drawWithCache {
            val bright = if (dark) Color(0xFFA5FFE0) else Color(0xFF88B3FF)
            val deep = if (dark) Color(0xFF14866E) else Color(0xFF1640BB)

            val sky = Brush.radialGradient(
                listOf(bright.copy(alpha = 0.28f), bright.copy(alpha = 0f)),
                Offset(130f, 55f), 63f,
            )
            val wing = Brush.linearGradient(listOf(bright, deep), Offset(122f, 15f), Offset(169f, 72f))
            val fold = Brush.linearGradient(listOf(Color.White, bright), Offset(160f, 15f), Offset(101f, 82f))

            val tail = path("M15 74c10 9 44 14 56-3 11-16-5-26-13-15-13 18 12 48 59 20")
            val dashed = Stroke(1.75f, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5.2f)))

            val back = path("M110 54l7 28q0.8 3 3.4 1.2L139 68l24-47Z")
            val upper = path("M111 56l-23-9q-5-2.2 0.4-4.1L170 14.7q4-1.6 2 2L122 62l-4 20Z")
            val crease = path("M111 56l60-41-49 47-4 20Z")
            val front = path("M122 62l48-47q3-1.9 2.7 2l-15.5 62.3q-1 4.5-5.7 1.6Z")
            val stars = path("M68 16q1 7 8 8-7 1-8 8-1-7-8-8 7-1 8-8ZM195 46q1 10 10 11-9 1-10 11-1-10-10-11 9-1 10-11Z")

            onDrawBehind {
                scale(size.width / 240f, pivot = Offset.Zero) {
                    drawRect(sky)
                    drawPath(tail, bright, style = dashed)
                    drawPath(stars, bright)
                    drawCircle(bright, 2.3f, Offset(181f, 83f))
                    drawCircle(bright, 1.8f, Offset(39f, 54f))
                    rotate(-6f, Offset(135f, 50f)) {
                        drawPath(back, deep)
                        drawPath(upper, fold)
                        drawPath(crease, colors.primary)
                        drawPath(front, wing)
                    }
                }
            }
        },
    )
}
