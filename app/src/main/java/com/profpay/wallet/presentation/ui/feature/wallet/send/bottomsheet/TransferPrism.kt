package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun path(data: String) = PathParser().parsePathString(data).toPath()

private val face = path(
    "M43 3H89C97 3 102 5.9 106.3 13.4L126.1 47.6Q132.1 58 126.1 68.4L106.3 102.6" +
        "C102 110.1 97 113 89 113H43C35 113 30 110.1 25.7 102.6L5.9 68.4Q-.1 58 5.9 47.6" +
        "L25.7 13.4C30 5.9 35 3 43 3Z",
)
private val edge = path("M3 58v22q0 5 3 10l20 35q5 10 17 10h46q12 0 17-10l20-35q3-5 3-10V58L66 91Z")
private val glare = path("M-2 0H82L26 112H-2Z M106 4h13L61 115H48Z")
private val star = path("M0 10Q9.5 9.5 10 0Q10.5 9.5 20 10Q10.5 10.5 10 20Q9.5 10.5 0 10")
private val tron = path("M74 63 113 71 124 80 97 115Z M74 63 103 85 113 71 M124 80 103 85 97 115")
private val shield = path("M99 62 124 71v17c0 12-10 21-25 28-15-7-25-16-25-28V71ZM88 88l8 8 15-17")
private val timer = path("M80 66h38M80 110h38M83 66v6q0 7 11 14l5 3 6-4q10-6 10-13v-6M83 110v-6q0-7 11-13l5-3 6 4q10 6 10 12v6M92 75h14")
private val check = path("M71 88 90 107 127 69")
private val cross = path("M80 69 118 107 M118 69 80 107")
private val clock = path("M99 62a26 26 0 1 0 .01 0M99 75v13l11 6")
private val shard = path("M0 -7 4.5 -1 0 7 -4.5 -1Z")
private val glints = listOf(Offset(-24f, 59f), Offset(209f, 35f), Offset(208f, 173f), Offset(-14f, 182f))
private val cells = listOf(
    Offset(58f, -6f), Offset(123f, 32f), Offset(123f, 108f),
    Offset(58f, 146f), Offset(-7f, 108f), Offset(-7f, 32f),
)

internal enum class PrismIcon { Shield, Hourglass, Check, Cross, Clock, Tron }

@Composable
internal fun TransferPrism(
    icon: PrismIcon,
    modifier: Modifier = Modifier,
    reveal: () -> Float = { 1f },
) {
    val processing = icon == PrismIcon.Hourglass
    val isResult = icon == PrismIcon.Check || icon == PrismIcon.Cross || icon == PrismIcon.Clock
    val dark = MaterialTheme.colorScheme.isGraphite
    val cycle = if (processing) {
        rememberInfiniteTransition(label = "transfer").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing)),
            label = "cellWave",
        )
    } else null

    Spacer(
        modifier.drawWithCache {
            val a = if (dark) Color(0xFF57CEB3) else Color(0xFF699FFF)
            val b = if (dark) Color(0xFF71CCB5) else Color(0xFF95BCFF)
            val c = if (dark) Color(0xFF278B7D) else Color(0xFF437BEC)
            val shades = listOf(a, c, a, b, c, b)

            val centerColor = when (icon) {
                PrismIcon.Check -> Color(0xFF32E7AF)
                PrismIcon.Cross -> Color(0xFFFF686D)
                PrismIcon.Clock -> Color(0xFFFFCB60)
                else -> if (dark) Color(0xFFB1FFE2) else Color(0xFFE1F4FF)
            }

            val ink = when (icon) {
                PrismIcon.Check -> Color(0xFF004E41)
                PrismIcon.Cross -> Color.White
                PrismIcon.Clock -> Color(0xFF6A3903)
                else -> if (dark) Color(0xFF117361) else Color(0xFF2251CE)
            }

            val sign = when (icon) {
                PrismIcon.Tron -> tron
                PrismIcon.Shield -> shield
                PrismIcon.Hourglass -> timer
                PrismIcon.Check -> check
                PrismIcon.Cross -> cross
                PrismIcon.Clock -> clock
            }

            val highlight = Brush.linearGradient(
                0f to Color(0xD9FFFFFF), 0.31f to Color(0x2EFFFFFF), 0.33f to Color(0x1AFFFFFF),
                0.76f to Color(0x05FFFFFF), 1f to Color(0x6BFFFFFF),
                start = Offset(3f, 14f), end = Offset(129f, 95f),
            )
            val refraction = Brush.horizontalGradient(
                0f to Color(0xBFFFFFFF), 0.19f to Color(0x73071042), 0.23f to Color(0xADFFFFFF),
                0.26f to Color(0x29FFFFFF), 0.74f to Color(0x40030D31), 0.77f to Color(0xE6FFFFFF),
                0.8f to Color(0x0DFFFFFF), 0.95f to Color(0x4D000D48), 1f to Color(0xB3FFFFFF),
                startX = 3f, endX = 129f,
            )

            val rim = Stroke(2.3f)
            val weight = when (icon) {
                PrismIcon.Check, PrismIcon.Cross -> 11f
                PrismIcon.Tron -> 4.5f
                PrismIcon.Clock -> 7.5f
                else -> 6f
            }
            val glyph = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round)

            val shadow = Brush.radialGradient(
                listOf(Color(0x6105163E), Color.Transparent), Offset(101f, 140f), 114f,
            )

            fun DrawScope.drawCell(color: Color, center: Boolean = false) {
                drawPath(edge, color, alpha = if (center) 1f else 0.72f)
                drawPath(edge, refraction)

                drawPath(face, color, alpha = if (center) 1f else 0.92f)
                drawPath(face, highlight)
                drawPath(face, Color.White, alpha = 0.92f, style = rim)

                if (!center) clipPath(face) { drawPath(glare, Color.White, alpha = 0.22f) }
            }

            fun DrawScope.drawHive(phase: Float, progress: Float) {
                cells.forEachIndexed { index, cell ->
                    val wave = cos((phase - index / 6f) * 2 * PI).toFloat()
                    val lift = if (processing) wave.coerceAtLeast(0f) else 0f

                    withTransform({
                        translate(cell.x, cell.y - lift * 12f)
                        scale(82f / 132f, 80f / 140f, Offset.Zero)
                    }) {
                        drawCell(lerp(shades[index], Color.White, lift * 0.38f))
                    }
                }

                val size = if (isResult) 0.72f + 0.24f * progress + 0.1f * sin(PI * progress).toFloat() else 0.79f
                val shift = if (icon == PrismIcon.Cross) {
                    sin(progress * PI * 4).toFloat() * 7f * (1f - progress)
                } else 0f

                translate(left = shift) {
                    translate(99f - 66f * size, 88f - 58f * size) {
                        scale(size, size, Offset.Zero) { drawCell(centerColor, center = true) }
                    }
                    drawPath(sign, ink, alpha = progress, style = glyph)
                }
            }

            onDrawBehind {
                // Фаза читается только при отрисовке. Волна идёт по часовой стрелке.
                val phase = cycle?.value ?: 0f
                val progress = if (isResult) reveal().coerceIn(0f, 1f) else 1f
                val sparkle = if (processing) 0.6f + 0.4f * cos(phase * 2 * PI).toFloat() else 1f

                withTransform({
                    scale(size.width / 235f, size.height / 235f, Offset.Zero)
                    translate(17f, 11f)
                    rotate(-13f, Offset(101f, 109f))
                }) {
                    drawCircle(shadow, radius = 114f, center = Offset(101f, 140f))
                    translate(top = 20f) {
                        scale(1f, 0.82f, Offset.Zero) { drawHive(phase, progress) }
                    }

                    if (isResult) {
                        scale(0.68f + 0.32f * progress, Offset(101f, 109f)) {
                            glints.forEach { point ->
                                translate(point.x, point.y) {
                                    drawPath(shard, centerColor, alpha = progress)
                                    translate(8f, -23f) {
                                        scale(0.57f, Offset.Zero) { drawPath(star, Color.White, alpha = progress) }
                                    }
                                }
                            }
                        }
                    }

                    translate(42f, 46f) { drawPath(star, Color.White) }
                    translate(177f, 94f) { scale(0.7f, Offset.Zero) { drawPath(star, Color.White) } }
                    translate(176f, 8f) { drawPath(star, Color.White, alpha = sparkle) }
                }
            }
        },
    )
}
