package com.profpay.feature.settings.presentation.security.devices.components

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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.profpay.wallet.presentation.ui.theme.isGraphite

private fun path(data: String) = PathParser().parsePathString(data).toPath()

@Composable
internal fun RecoveryFolderArt(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite

    Spacer(
        modifier.drawWithCache {
            val base = if (dark) Color(0xFF142F2B) else Color(0xFF102D80)
            val light = if (dark) Color(0xFFC0F7E7) else Color(0xFFE0ECFF)
            val edge = if (dark) Color(0xFF90F3D9) else Color(0xFFBDD9FF)
            val accent = if (dark) Color(0xFF308575) else Color(0xFF568AFF)
            val cover = Brush.linearGradient(listOf(light, edge, accent), Offset(18f, 24f), Offset(77f, 79f))
            val body = Brush.linearGradient(listOf(accent, base), Offset(39f, 12f), Offset(86f, 75f))
            val lock = Brush.linearGradient(listOf(accent, base), Offset(67f, 56f), Offset(99f, 83f))

            val folder = path("M9 65V19q0-7 7-7h24l10 10h39q7 0 7 7v38q0 7-7 7H17q-8 0-8-9Z")
            val page = path("M33 51V11q0-5 5-5h32l15 15v31Z")
            val corner = path("M70 6v15h15")
            val lines = path("M42 18h18M42 25h23")
            val front = path("M11 68 6 36q-1-6 5-6h78q6 0 5 6l-4 31q-1 7-8 7H19q-7 0-8-6Z")
            val cell = path("M47 40l11 6v12l-11 6-11-6V46Z")
            val shackle = path("M72 58v-7a11 11 0 0 1 22 0v7")

            onDrawBehind {
                scale(size.width / 110f, pivot = Offset.Zero) {
                    rotate(-8f, Offset(54f, 46f)) {
                        drawPath(folder, body)
                        drawPath(folder, edge, style = Stroke(1.7f))
                        drawPath(page, Color.White)
                        drawPath(page, edge, style = Stroke(1f))
                        drawPath(corner, edge)
                        drawPath(lines, accent, alpha = .6f, style = Stroke(2.5f, cap = StrokeCap.Round))
                        drawPath(front, cover)
                        drawPath(front, light, style = Stroke(1.6f))
                        drawPath(cell, accent, alpha = .55f, style = Stroke(2f))
                    }

                    drawPath(shackle, base, style = Stroke(7f))
                    drawPath(shackle, light, style = Stroke(4f))
                    drawRoundRect(lock, Offset(65f, 55f), Size(36f, 28f), CornerRadius(7f))
                    drawRoundRect(light, Offset(65f, 55f), Size(36f, 28f), CornerRadius(7f), style = Stroke(1.8f))
                    drawLine(Color.White, Offset(83f, 67f), Offset(83f, 73f), 3.5f, StrokeCap.Round)
                    drawCircle(Color.White, 3.4f, Offset(83f, 66f))
                }
            }
        },
    )
}

@Composable
internal fun DeviceMapArt(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val entry = remember { Animatable(0f) }

    LaunchedEffect(entry) {
        entry.animateTo(1f, tween(460))
    }

    Spacer(
        modifier.aspectRatio(150f / 178f).drawWithCache {
            val ink = if (dark) Color(0xFF142F2B) else Color(0xFF102D80)
            val rim = if (dark) Color(0xFF90F3D9) else Color(0xFFBDD9FF)
            val edge = if (dark) Color(0xFF308575) else Color(0xFF568AFF)
            val glass = Brush.linearGradient(listOf(Color.White, rim, edge), Offset(47f, 20f), Offset(94f, 144f))
            val map = Brush.linearGradient(listOf(ink, edge), Offset(45f, 20f), Offset(86f, 110f))
            val gold = Brush.linearGradient(
                listOf(Color(0xFFFFE4A8), Color(0xFFFFB452), Color(0xFFFF853E)),
                Offset(10f, 4f), Offset(33f, 62f),
            )

            val grid = Path()
            repeat(19) { i ->
                grid.moveTo(i * 8f - 56f, -15f)
                grid.cubicTo(i * 2f + 126f, 52f, i * 6f - 80f, 128f, i * 14f - 42f, 245f)
            }
            val streets = path(
                "M31 53 72 69 88 47 108 54M64 12 50 42 100 74 64 132 51 124M23 95 69 81 53 50" +
                    "M91 48l-4-24M70 101l37 9M91 98l15-18M73 151l29-30M31 40 77 91 40 121M43 69l42-4 15-37" +
                    "M75 5l-8 39-11 20M109 75 89 87 73 83M60 88l30 40M52 45l44-8M44 104l64 22",
            )
            val river = path("M12 108C39 123 67 106 76 90S83 56 113 69")
            val shine = path("M42 96 86 13H37Z")
            val display = path("M55 24H92Q102 24 102 34V129Q102 139 92 139H55Q45 139 45 129V34Q45 24 55 24Z")
            val pin = path("M24 64C20 62 0 40 0 25a24 24 0 0 1 48 0C48 40 28 62 24 64Z")
            val gleam = path("M6 22Q9 9 21 7")
            val body = Size(67f, 125f)
            val radius = CornerRadius(14f)

            onDrawBehind {
                val remaining = 1f - entry.value

                scale(size.width / 150f, pivot = Offset.Zero) {
                    drawPath(grid, rim, alpha = .2f, style = Stroke(.75f))
                    for (i in 0..2) {
                        val rx = 64f - i * 16f
                        val ry = 20f - i * 6f
                        drawOval(rim, Offset(75f - rx, 142f - ry), Size(rx * 2, ry * 2), alpha = .35f, style = Stroke(.7f))
                    }

                    rotate(13f - 6f * remaining, Offset(75f, 84f)) {
                        drawRoundRect(ink, Offset(46f, 21f), body, radius)
                        drawRoundRect(glass, Offset(40f, 19f), body, radius)
                        drawRoundRect(Color.White, Offset(40f, 19f), body, radius, style = Stroke(1.7f))

                        clipPath(display) {
                            drawPath(display, map)
                            drawPath(streets, rim, alpha = .5f, style = Stroke(1.4f))
                            drawPath(river, Color.White, alpha = .45f, style = Stroke(6f))
                            drawCircle(rim, 9f, Offset(69f, 100f), style = Stroke(1f))
                            drawCircle(Color.White, 3f, Offset(69f, 100f))
                            drawPath(shine, Color.White, alpha = .12f)
                        }

                        drawPath(display, ink, style = Stroke(1.5f))
                        drawCircle(ink, 2f, Offset(73f, 29f))
                        drawLine(Color.White, Offset(64f, 134f), Offset(82f, 134f), 1.65f, StrokeCap.Round)
                    }

                    translate(21f, 49f - remaining * 16f) {
                        rotate(-12f, Offset(24f, 31f)) {
                            translate(4f, 2f) { drawPath(pin, Color(0xFFAA5327)) }
                            drawPath(pin, gold)
                            drawPath(pin, Color(0xFFFFF3CD), style = Stroke(1.6f))
                            drawCircle(Color(0xFFFFEFC0), 10.5f, Offset(24f, 25f))
                            drawCircle(ink, 9.5f, Offset(24f, 24f))
                            drawPath(gleam, Color.White, alpha = .74f, style = Stroke(3f, cap = StrokeCap.Round))
                        }
                    }
                }
            }
        },
    )
}

@Composable
internal fun DeviceIllustration(model: String?, current: Boolean, modifier: Modifier = Modifier) {
    val tablet = model?.contains("tab", ignoreCase = true) == true || model?.contains("pad", ignoreCase = true) == true

    Spacer(
        modifier.drawWithCache {
            val palette = when {
                current -> listOf(Color(0xFF14286C), Color(0xFF5A92FF), Color(0xFFB8E4FF))
                tablet -> listOf(Color(0xFF073C46), Color(0xFF20BAAB), Color(0xFFC4F9CC))
                else -> listOf(Color(0xFF302475), Color(0xFFA288FF), Color(0xFFFFC6D9))
            }
            val base = Brush.linearGradient(palette, Offset(10f, 2f), Offset(24f, 57f))
            val wave = Brush.linearGradient(palette.reversed(), Offset(7f, 15f), Offset(37f, 48f))
            val crest = path("M-5 41C2 4 38 38 45-3V62H0Z")
            val bottom = path("M-4 52C13 20 33 55 48 13V64H0Z")
            val light = path("M-3 57C17 46 22 53 51 24V61H0Z")
            val display = if (tablet) {
                path("M6 8H40Q43 8 43 11V49Q43 52 40 52H6Q3 52 3 49V11Q3 8 6 8Z")
            } else {
                path("M14 3H32Q36 3 36 7V53Q36 57 32 57H14Q10 57 10 53V7Q10 3 14 3Z")
            }

            onDrawBehind {
                val factor = minOf(size.width / 46f, size.height / 60f)
                translate(center.x - 23f * factor, center.y - 30f * factor) {
                    scale(factor, pivot = Offset.Zero) {
                        drawPath(display, Color(0xFF9DADC4), style = Stroke(5f))
                        drawPath(display, Color(0xFF101825), style = Stroke(3.2f))
                        clipPath(display) {
                            drawPath(display, base)
                            drawPath(crest, wave)
                            drawPath(bottom, base)
                            drawPath(light, wave)
                        }

                        if (!tablet) {
                            drawCircle(Color(0xFF111626), 1f, Offset(23f, 5.6f))
                            drawLine(Color.White, Offset(19f, 55f), Offset(27f, 55f), .8f, StrokeCap.Round)
                        }
                    }
                }
            }
        },
    )
}
