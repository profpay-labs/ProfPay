package com.profpay.wallet.presentation.ui.feature.splash

import android.graphics.Paint
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import com.profpay.wallet.R
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos

private val arrival = CubicBezierEasing(0.16f, 0.76f, 0.26f, 1f)
private val sweep = CubicBezierEasing(0.48f, 0f, 0.24f, 1f)

internal fun reveal(millis: Float, start: Int, duration: Int) =
    arrival.transform(((millis - start) / duration).coerceIn(0f, 1f))

private fun path(data: String) = PathParser().parsePathString(data).toPath()

private val face = path(
    "M-21 -36H21Q27 -36 31 -31L52 -5Q56 0 52 5L31 31Q27 36 21 36H-21" +
        "Q-27 36 -31 31L-52 5Q-56 0 -52 -5L-31 -31Q-27 -36 -21 -36Z",
)
private val side = path("M-54 0V14Q-54 17 -51 20L-31 45Q-27 50 -21 50H21Q27 50 31 45L51 20Q54 17 54 14V0Z")
private val rim = path("M-52 13L-31 39Q-26 45 -21 45H21Q26 45 31 39L52 13")
private val glare = path("M-67 -39H-2L-46 42H-70ZM4 -39H16L-25 43H-38ZM48 -38H55L14 44H6Z")
private val refraction = path("M-58 -5Q-9 12 23 0L58 -17V46H-55Z")
private val bevel = path("M-53 -1L-27 -36H24L-7 -32L-25 -30Z M-23 36L24 36L53 0L27 29Q24 33 13 34Z")
private val highlight = path("M-26 -34H14L-25 33L-49 3Z")
private val shine = path("M-9 -46H38L-9 46H-56Z")
private val star = path("M0 -10Q1.5 -1.5 9 0Q1.5 1.5 0 10Q-1.5 1.5 -9 0Q-1.5 -1.5 0 -10Z")

private data class Cell(
    val position: Offset,
    val drift: Offset,
    val start: Int
) {
    val angle = atan2(position.y, position.x)
}

private val seal = Cell(Offset(0f, -14f), Offset(0f, -72f), 288)
private val cells = listOf(
    Cell(Offset(0f, -77f), Offset(0f, -58f), 0),
    Cell(Offset(-86f, -38.5f), Offset(-52f, -32f), 52),
    Cell(Offset(86f, -38.5f), Offset(52f, -32f), 52),
    Cell(Offset(-86f, 38.5f), Offset(-52f, 32f), 104),
    Cell(Offset(86f, 38.5f), Offset(52f, 32f), 104),
    Cell(Offset(0f, 77f), Offset(0f, 58f), 156),
    seal,
)

@Composable
internal fun SplashPrism(
    dark: Boolean,
    elapsed: () -> Float,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    val vault = stringResource(R.string.vault_path)
    val wave = if (loading) {
        rememberInfiniteTransition(label = "PrismWave").animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(1150, easing = LinearEasing)),
            label = "PrismPhase",
        )
    } else null

    Box(
        modifier = modifier.aspectRatio(340f / 297f).inlay(dark, elapsed),
        contentAlignment = Alignment.Center,
    ) {
        cells.forEach { cell ->
            // Оставляем поля для тени. При движении меняются только параметры слоя.
            Spacer(
                Modifier
                    .fillMaxWidth(160f / 340f)
                    .aspectRatio(160f / 150f)
                    .graphicsLayer {
                        val unit = size.width / 160f
                        val progress = reveal(elapsed(), cell.start, if (cell == seal) 430 else 445)
                        val approach = (progress / 0.8f).coerceAtMost(1f)
                        val settle = ((progress - 0.8f) / 0.2f).coerceAtLeast(0f)
                        val point = cell.position + cell.drift * (1f - approach)
                        val lift = if (wave != null && cell != seal) {
                            4f * (1f + cos(wave.value - cell.angle))
                        } else 0f

                        alpha = approach
                        scaleX = 0.67f + 0.35f * approach - 0.02f * settle
                        scaleY = scaleX
                        translationX = point.x * unit
                        translationY = (point.y - 3.5f + 2f * (approach - settle) - lift) * unit
                    }.glassCell(dark, if (cell == seal) vault else null, elapsed),
            )
        }
    }
}

private fun Modifier.inlay(dark: Boolean, elapsed: () -> Float) = drawWithCache {
    val line = if (dark) Color(0xFFB1FFE5) else Color(0xFFAEDFFF)
    val glint = if (dark) Color(0xFFDAFFFA) else Color(0xFFECFBFF)
    val stroke = Stroke(0.24f)

    onDrawBehind {
        val time = elapsed()
        scale(size.width / 340f, pivot = Offset.Zero) {
            val opacity = reveal(time, 150, 530) * 0.36f
            translate(170f, 156f) {
                repeat(7) { i ->
                    scale(3.17f + i * 0.125f, 3.43f + i * 0.106f, Offset.Zero) {
                        drawPath(face, line, alpha = opacity * (0.54f - i * 0.071f), style = stroke)
                    }
                }
            }

            fun spark(x: Float, y: Float, radius: Float, start: Int) {
                val progress = reveal(time, start, 350)
                if (progress == 0f) return

                val rise = (progress / 0.6f).coerceAtMost(1f)
                val settle = ((progress - 0.6f) / 0.4f).coerceAtLeast(0f)
                val factor = radius * (1.36f * rise - 0.36f * settle)
                withTransform({
                    translate(x, y)
                    scale(factor, factor, Offset.Zero)
                    rotate(-36f + 42f * rise - 6f * settle, Offset.Zero)
                }) { drawPath(star, glint, alpha = rise) }
            }

            spark(272f, 41f, 1f, 440)
            spark(248f, 27f, 0.43f, 494)
            spark(46f, 219f, 0.65f, 548)
        }
    }
}

internal fun Modifier.glassCell(
    dark: Boolean,
    vault: String? = null,
    elapsed: () -> Float = { 0f },
    selection: (() -> Float)? = null,
) = drawWithCache {
    val ice = if (dark) Color(0xFFB6FFEB) else Color(0xFFDCEFFF)
    val light = if (dark) Color(0xFF8BF0D7) else Color(0xFFB6D6FF)
    val mid = if (dark) Color(0xFF2C957D) else Color(0xFF608FFF)
    val base = if (dark) Color(0xFF0C6057) else Color(0xFF335BDE)
    val silver = if (dark) Color(0xFF68B59F) else Color(0xFFC2DAFF)
    val deep = if (dark) Color(0xFF064B45) else Color(0xFF092994)
    val ink = if (dark) Color(0xFF0B6655) else Color(0xFF1F50D7)

    val logo = vault?.let { path(it).apply { fillType = PathFillType.EvenOdd } }

    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = base.toArgb()
        val shade = if (dark) Color(0xFF021818) else Color(0xFF031C84)
        setShadowLayer(if (logo == null) 16f else 12f, 0f, 11f, shade.toArgb())
    }

    val edge = Brush.linearGradient(
        0f to ice, 0.05f to mid, 0.218f to base, 0.245f to ice, 0.29f to silver,
        0.51f to mid, 0.71f to silver, 0.76f to Color.White, 0.79f to mid, 0.94f to base, 1f to light,
        start = Offset(-54f, 22.5f), end = Offset(54f, 28f),
    )
    val pearl = if (dark) Color(0xFFE3FFF6) else Color(0xFFEEF6FF)
    val whiteFace = Brush.linearGradient(listOf(Color.White, pearl, ice), Offset(-54f, -32f), Offset(22f, 36f))
    val top = if (logo == null) {
        Brush.linearGradient(
            0f to ice, 0.27f to light, 0.57f to mid, 1f to base,
            start = Offset(-37f, -36f), end = Offset(30f, 36f),
        )
    } else {
        whiteFace
    }

    val reflection = Brush.horizontalGradient(
        listOf(Color.Transparent, Color(0xAAFFFFFF), Color.Transparent), -49f, 37f,
    )

    val thin = Stroke(1f)
    val outline = Stroke(1.5f)

    onDrawBehind {
        translate(center.x, center.y) {
            scale(size.width / 160f, pivot = Offset.Zero) {
                drawIntoCanvas { it.nativeCanvas.drawPath(side.asAndroidPath(), shadow) }
                drawPath(side, edge)
                drawPath(side, ice, alpha = 0.74f, style = thin)
                drawPath(rim, ice, alpha = 0.38f, style = thin)
                drawPath(face, top)
                drawPath(face, if (logo == null) ice else Color.White, style = outline)

                if (logo == null) {
                    clipPath(face) {
                        drawPath(glare, Color.White, alpha = 0.22f)
                        drawPath(refraction, deep, alpha = 0.16f)
                        drawPath(bevel, Color.White, alpha = 0.4f)
                    }
                    scale(0.947f, 0.93f, Offset.Zero) {
                        drawPath(face, ice, alpha = 0.69f, style = thin)
                    }
                    if (selection != null) {
                        val progress = selection()
                        drawPath(face, deep, alpha = 0.34f * (1f - progress))
                        drawPath(face, whiteFace, alpha = progress)
                    }
                } else {
                    drawPath(highlight, Color.White, alpha = 0.38f)
                    scale(0.53f, 0.427f, Offset.Zero) {
                        translate(-50f, -50f) { drawPath(logo, ink) }
                    }

                    val phase = sweep.transform(((elapsed() - 494f) / 440f).coerceIn(0f, 1f))
                    if (phase > 0f && phase < 1f) {
                        clipPath(face) {
                            translate(left = -65f + 175f * phase) {
                                drawPath(shine, reflection, alpha = 1f - abs(2f * phase - 1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
