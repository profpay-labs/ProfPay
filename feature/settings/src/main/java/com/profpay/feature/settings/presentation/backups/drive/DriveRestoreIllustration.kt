package com.profpay.feature.settings.presentation.backups.drive

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun DriveRestoreIllustration(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val opening = remember { Animatable(0f) }

    LaunchedEffect(opening) {
        opening.animateTo(1f, tween(460))
    }

    Spacer(
        modifier
            .aspectRatio(154f / 158f)
            .drawWithCache {
                val light = if (dark) Color(0xFFEDFFF8) else Color(0xFFF5FAFF)
                val rim = if (dark) Color(0xFF87DDBF) else Color(0xFFABCAFF)
                val base = if (dark) Color(0xFF3DA88C) else Color(0xFF4777E6)
                val edge = if (dark) Color(0xFF115340) else Color(0xFF123996)

                fun path(data: String) = PathParser().parsePathString(data).toPath()

                val cloud = path("M40 104a26 26 0 0 1-3-52 36 36 0 0 1 70-2 27 27 0 0 1 5 54Z")
                val gloss = path("M45 52a29 29 0 0 1 33-22M33 95q-7-2-9-9m94-6a13 13 0 0 0-6-12")
                val inset = path("M54 85V68a7 7 0 0 1 7-7h30a7 7 0 0 1 7 7v18")
                val badge = path(
                    "M-6-33Q0-36 6-33L26-22Q31-19 31-13V13Q31 19 26 22L6 33Q0 36-6 33L-26 22Q-31 19-31 13V-13Q-31-19-26-22Z",
                )
                val arrow = path("M0-15v28m-11-11 11 11 11-11")

                val glass = Brush.linearGradient(listOf(light, rim), Offset(14f, 20f), Offset(49f, 104f))
                val enamel = Brush.linearGradient(listOf(base, edge), Offset(-19f, -34f), Offset(6f, 34f))
                val outline = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val arrowStroke = Stroke(5.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)

                onDrawBehind {
                    val remaining = 1f - opening.value

                    scale(size.width / 154f, pivot = Offset.Zero) {
                        for (radius in 60..76 step 8) {
                            drawCircle(base, radius.toFloat(), Offset(77f, 79f), alpha = 0.23f, style = Stroke(0.8f))
                        }

                        translate(top = 8f + 6f * remaining) {
                            translate(top = 5f) {
                                drawPath(cloud, base)
                                drawPath(cloud, edge, style = Stroke(2f))
                            }

                            drawPath(cloud, glass)
                            drawPath(cloud, light, style = outline)
                            drawPath(gloss, light, alpha = 0.8f, style = outline)
                            drawPath(inset, base, alpha = 0.45f, style = Stroke(2f))
                        }

                        translate(77f, 109f - 18f * remaining) {
                            drawPath(badge, enamel)
                            drawPath(badge, light, style = outline)
                            drawPath(arrow, light, style = arrowStroke)
                        }
                    }
                }
            },
    )
}
