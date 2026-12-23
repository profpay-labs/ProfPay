package com.profpay.feature.settings.presentation.security.components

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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun SecurityBackupsCard(modifier: Modifier = Modifier, inline: Boolean = false) {
    SecurityShortcutCard(
        title = "Копии кошельков",
        description = if (inline) "Файл .ppwallet и\u00A0Google\u00A0Drive" else "Файл .ppwallet\nи Google Drive",
        colors = MaterialTheme.colorScheme.softShortcut,
        inline = inline,
        modifier = modifier,
    ) { BackupFolderIllustration(it) }
}

@Composable
fun BackupFolderIllustration(modifier: Modifier = Modifier, showClock: Boolean = false) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val opening = remember { Animatable(0f) }

    LaunchedEffect(opening) {
        opening.animateTo(1f, tween(460))
    }

    Spacer(
        modifier.aspectRatio(154f / 158f).drawWithCache {
            val light = if (dark) Color(0xFFEDFFF8) else Color(0xFFF5FAFF)
            val rim = if (dark) Color(0xFF87DDBF) else Color(0xFFABCAFF)
            val base = if (dark) Color(0xFF3DA88C) else Color(0xFF4777E6)
            val edge = if (dark) Color(0xFF115340) else Color(0xFF123996)

            fun path(data: String) = PathParser().parsePathString(data).toPath()

            val back = path("M17 51Q17 41 27 41H54L68 53H122Q132 53 132 64V120Q132 130 122 130H28Q17 130 17 119Z")
            val paper = path("M52 32Q52 24 60 24H104L120 40V106H52Z")
            val fold = path("M104 24V35Q104 40 109 40H120Z")
            val lines = path("M64 39H86M64 47H98")
            val pocket = path("M21 67H55L68 57H130Q139 57 138 67L129 119Q128 127 119 127H25Q16 127 16 118L11 77Q10 67 21 67Z")
            val reflection = path("M15 90 61 64H45L14 80Z")

            val cell = path("M0-6 5.2-3V3L0 6-5.2 3V-3Z")
            val badge = path(
                "M-5-26Q0-29 5-26L21-17Q25-15 25-10V10Q25 15 21 17L5 26Q0 29-5 26L-21 17Q-25 15-25 10V-10Q-25-15-21-17Z",
            )
            val shackle = path("M-6-3V-7A6 6 0 0 1 6-7V-3")
            val hands = path("M0-8V0L6 4")
            val outline = Stroke(1.6f, join = StrokeJoin.Round)
            val stroke = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)

            val backFill = Brush.linearGradient(listOf(rim, edge), Offset(17f, 41f), Offset(109f, 130f))
            val pageFill = Brush.linearGradient(listOf(light, rim), Offset(52f, 24f), Offset(79f, 106f))
            val pocketFill = Brush.linearGradient(listOf(light, rim), Offset(11f, 57f), Offset(117f, 122f))
            val badgeFill = Brush.linearGradient(listOf(base, edge), Offset(-25f, -28f), Offset(5f, 28f))

            onDrawBehind {
                val remaining = 1f - opening.value

                scale(size.width / 154f, pivot = Offset.Zero) {
                    for (radius in 60..76 step 8) {
                        drawCircle(base, radius.toFloat(), Offset(77f, 79f), alpha = 0.23f, style = Stroke(0.8f))
                    }

                    rotate(-8f, Offset(76f, 81f)) {
                        drawPath(back, backFill)
                        drawPath(back, rim, style = outline)

                        // При открытии лист выходит из кармана, не меняя высоту карточки.
                        translate(top = remaining * 16f) {
                            rotate(-6f, Offset(72f, 75f)) {
                                val corner = CornerRadius(8f)
                                drawRoundRect(rim, Offset(36f, 34f), Size(72f, 81f), corner)
                                drawRoundRect(edge, Offset(36f, 34f), Size(72f, 81f), corner, style = Stroke(1f))
                            }

                            rotate(13f - remaining * 10f, Offset(87f, 70f)) {
                                drawPath(paper, pageFill)
                                drawPath(paper, edge, style = outline)
                                drawPath(fold, rim)
                                drawPath(fold, base, style = outline)
                                drawPath(lines, base, style = stroke)
                            }
                        }

                        translate(top = 4f) {
                            drawPath(pocket, base)
                            drawPath(pocket, edge, style = outline)
                        }

                        drawPath(pocket, pocketFill)
                        drawPath(pocket, light, style = Stroke(2.4f, join = StrokeJoin.Round))
                        drawPath(reflection, light, alpha = 0.55f)

                        translate(57f, 96f) {
                            drawPath(cell, base)
                            for (index in 0..5) {
                                rotate(60f * index, Offset.Zero) {
                                    translate(left = 10.4f) { drawPath(cell, edge, style = outline) }
                                }
                            }
                        }
                    }

                    translate(109f, 114f + remaining * 10f) {
                        rotate(7f, Offset.Zero) {
                            drawPath(badge, badgeFill)
                            drawPath(badge, light, style = Stroke(2.5f))

                            if (showClock) {
                                drawCircle(light, 14f, Offset.Zero, style = Stroke(2.7f))
                                rotate(-80f * remaining, Offset.Zero) { drawPath(hands, light, style = stroke) }
                            } else {
                                drawPath(shackle, light, style = stroke)
                                drawRoundRect(light, Offset(-10f, -3f), Size(20f, 15f), CornerRadius(4f))
                                drawLine(edge, Offset(0f, 3f), Offset(0f, 6f), 3f, StrokeCap.Round)
                            }
                        }
                    }
                }
            }
        },
    )
}
