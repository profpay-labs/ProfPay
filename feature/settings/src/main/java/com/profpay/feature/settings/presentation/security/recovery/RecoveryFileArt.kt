package com.profpay.feature.settings.presentation.security.recovery

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite

private fun path(data: String) = PathParser().parsePathString(data).toPath()

@Composable
internal fun RecoveryFileArt(open: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite

    Spacer(
        modifier.aspectRatio(206f / 116f).drawWithCache {
            val light = if (dark) Color(0xFFB0FFE7) else Color(0xFFA9DCFF)
            val glass = if (dark) Color(0xFF2ED5AE) else Color(0xFF346DFF)
            val deep = if (dark) Color(0xFF105A51) else Color(0xFF133791)
            val spark = if (dark) Color(0xFF71E5CA) else Color(0xFF93B8FF)
            val shadow = Brush.radialGradient(listOf(glass.copy(alpha = .32f), Color.Transparent), Offset.Zero, 89f)
            val shine = path("M36 29q0 7 7 8-7 1-7 8-1-7-8-8 7-1 8-8M165 14q0 5 6 6-6 1-6 7-1-6-7-7 6-1 7-6")
            val crosses = path("M49 10h3m-1.5-1.5v3M186 39h5m-2.5-2.5v5")

            val cover = path("M58 23q0-11 11-11h38l22 21v53q0 11-11 11H69q-11 0-11-11Z")
            val coverFill = Brush.linearGradient(listOf(light, glass, deep), Offset(58f, 12f), Offset(108f, 89f))
            val reflection = path("M61 44 94 15H69q-8 0-8 8Z")
            val paper = path("M72 16q0-11 11-11h35l21 21v56q0 11-11 11H83q-11 0-11-11Z")
            val paperFill = Brush.linearGradient(listOf(Color.White, Color(0xFFD4E7FC)), Offset(72f, 5f), Offset(132f, 93f))
            val fold = path("M118 5v14q0 7 7 7h14Z")
            val lines = path("M84 23h21m-21 8h27M84 77h26")
            val cell = path("M93 42q2-1 4 0l8 5q2 1 2 3v10q0 2-2 3l-8 5q-2 1-4 0l-8-5q-2-1-2-3V50q0-2 2-3Z")

            val shackle = path(if (open) "M-16-5v-10a16 16 0 0 1 32 0" else "M-16-3v-10a16 16 0 0 1 32 0v10")
            val metal = Brush.linearGradient(
                listOf(Color(0xFFF8FFFF), Color(0xFFBAD6EF), Color.White, Color(0xFF9BB9E7)),
                Offset(-16f, -28f),
                Offset(16f, -14f),
            )
            val lock = Brush.linearGradient(listOf(light, glass, deep), Offset(-15f, -9f), Offset(15f, 28f))
            val glint = path("M-24 8V2q0-10 10-10h28q9 0 10 8C9-6-4 18-24 8")
            val keyhole = path("M-2.8 12a5.6 5.6 0 1 1 5.6 0l1 7q.2 1.5-1.6 1.5h-4.4q-1.8 0-1.6-1.5Z")

            onDrawBehind {
                scale(size.width / 206f, pivot = Offset.Zero) {
                    translate(104f, 104f) {
                        scale(1f, 12f / 89f, Offset.Zero) { drawCircle(shadow, 89f, Offset.Zero) }
                        drawOval(colors.primary, Offset(-73f, -9f), Size(146f, 18f), alpha = .15f, style = Stroke(1f))
                    }
                    drawPath(shine, spark)
                    drawPath(crosses, spark, style = Stroke(1.8f, cap = StrokeCap.Round))
                    drawCircle(Color(0xFF55CBB2), 2.1f, Offset(23f, 79f))
                    drawCircle(Color(0xFF39D4B0), 2.5f, Offset(174f, 61f))

                    rotate(-12f, Offset(94f, 61f)) {
                        translate(top = 3f) { drawPath(cover, deep, alpha = .75f) }
                        drawPath(cover, coverFill)
                        drawPath(cover, light, style = Stroke(1.6f))
                        drawPath(reflection, Color.White, alpha = .25f)
                    }

                    rotate(7f, Offset(104f, 48f)) {
                        translate(-2f, 5f) { drawPath(paper, deep, alpha = .34f) }
                        drawPath(paper, paperFill)
                        drawPath(paper, Color(0xFFB8D5F4), style = Stroke(1.5f))
                        drawPath(fold, Color(0xFF91BDF8))
                        drawPath(lines, Color(0xFF91ACD5), style = Stroke(3.7f, cap = StrokeCap.Round))
                        drawPath(cell, Color(0xFFC2DAFF))
                        drawPath(cell, Color(0xFF82ADF9), style = Stroke(1.2f))
                        scale(.5f, Offset(95f, 55f)) { drawPath(cell, Color.White) }
                    }

                    translate(132f, 74f) {
                        rotate(-5f, Offset.Zero) {
                            drawPath(shackle, Color(0x85092561), style = Stroke(9.5f, cap = StrokeCap.Round))
                            drawPath(shackle, metal, style = Stroke(7.5f, cap = StrokeCap.Round))

                            val corner = CornerRadius(11f)
                            drawRoundRect(deep, Offset(-25f, -7f), Size(50f, 38f), corner)
                            drawRoundRect(lock, Offset(-25f, -9f), Size(50f, 37f), corner)
                            drawRoundRect(Color.White, Offset(-25f, -9f), Size(50f, 37f), corner, style = Stroke(1.5f))
                            drawPath(glint, Color.White, alpha = .19f)
                            drawPath(keyhole, Color.White)
                        }
                    }
                }
            }
        },
    )
}
