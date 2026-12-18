package com.profpay.wallet.presentation.ui.feature.wallet.walletSystem

import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

internal class WalletCardColors(
    val base: Color,
    val middle: Color,
    val glow: Color,
    val edge: Color,
    val line: Color,
    val metal: Color,
    val shadow: Color,
    val title: Color,
    val detail: Color,
)

private val lightCards = listOf(
    WalletCardColors(
        Color(0xFF112E9E), Color(0xFF285EEA), Color(0xFF70A8FF), Color(0x669AB9FF),
        Color(0xFFB3DEFF), Color(0xFFACCCFF), Color(0xA10527A1), Color.White, Color(0xFFE2EEFF),
    ),
    WalletCardColors(
        Color(0xFFEAEAFF), Color(0xFFD7CEFF), Color(0xFFC0AFFF), Color(0x56B39BFF),
        Color(0xFF7751E7), Color(0xFF987BE8), Color(0x705B3DBC), Color(0xFF2B2451), Color(0xFF574E86),
    ),
    WalletCardColors(
        Color(0xFFFFF2E3), Color(0xFFFFD5AE), Color(0xFFF2B38D), Color(0x50CF8A53),
        Color(0xFFBF7631), Color(0xFFDB8852), Color(0x7087441E), Color(0xFF4E2C22), Color(0xFF7D4923),
    ),
)

private val darkCards = listOf(
    WalletCardColors(
        Color(0xFF102C30), Color(0xFF155746), Color(0xFF358B79), Color(0x5388E6C1),
        Color(0xFF89F6D2), Color(0xFF65DFB8), Color(0xC2001E1A), Color(0xFFF2FFFC), Color(0xFFB9EEE0),
    ),
    WalletCardColors(
        Color(0xFF201D32), Color(0xFF373356), Color(0xFF635AA0), Color(0x42BBA3FF),
        Color(0xFFB2B1FF), Color(0xFFAD9CF2), Color(0xA1110E36), Color(0xFFEEE8FF), Color(0xFFCEC2F1),
    ),
    WalletCardColors(
        Color(0xFF2E2020), Color(0xFF704133), Color(0xFF915E47), Color(0x41FFC799),
        Color(0xFFBF7631), Color(0xFFD39771), Color(0x7087441E), Color(0xFFFFF8EB), Color(0xFFFFC798),
    ),
)

internal fun walletCardColors(id: Long, dark: Boolean): WalletCardColors {
    val palette = if (dark) darkCards else lightCards
    // Цвет остаётся у кошелька после переименования, переключения и удаления соседних карт.
    return palette[(id - 1).mod(palette.size)]
}

private val waves = List(36) { index ->
    val n = index * 3.25f
    Path().apply {
        moveTo(92 + n, -18f)
        cubicTo(249 + n * 0.25f, 10 + n * 0.15f, 118 + n * 1.03f, 131 - n * 0.6f, 212 + n * 0.52f, 173 - n * 0.75f)
        cubicTo(306 + n * 0.01f, 215 - n * 0.9f, 360 + n * 0.7f, 108 - n * 0.65f, 388f, 175 - n * 1.1f)
    }
}

internal fun primaryWalletCardColors(dark: Boolean): WalletCardColors =
    if (dark) darkCards.first() else lightCards.first()

// Границы логотипа заданы в долях карточки, независимо от плотности экрана.
internal fun Modifier.walletArtwork(
    colors: WalletCardColors,
    vaultPath: String,
    vaultBounds: Rect = Rect(0.557f, 0.15f, 0.967f, 0.98f),
) = drawWithCache {
    val width = size.width
    val height = size.height
    val background = Brush.linearGradient(
        0.04f to colors.base, 0.69f to colors.middle, 1f to colors.base,
        end = Offset(width * 1.14f, height * 1.12f),
    )
    val glow = Brush.radialGradient(
        listOf(colors.glow, colors.glow.copy(alpha = 0f)),
        center = Offset(width * 0.91f, -height * 0.08f),
        radius = width * 0.66f,
    )
    val waveStroke = Stroke(0.76f)

    // Лицевая грань и торец используют тот же контур, что и значок приложения.
    val vault = PathParser().parsePathString(vaultPath).toPath().apply {
        fillType = PathFillType.EvenOdd
        asAndroidPath().transform(
            Matrix().apply {
                setTranslate(-49f, -50f)
                postScale(1f, 0.91f)
                postSkew(0.123f, 0f)
                postRotate(-13f)
                postTranslate(49f, 50f)
            }
        )
    }

    val unit = minOf(width * vaultBounds.width / 135, height * vaultBounds.height / 137)
    val left = width * vaultBounds.center.x - 51.5f * unit
    val top = height * vaultBounds.center.y - 53.5f * unit

    val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.metal.toArgb()
        setShadowLayer(7.dp.toPx(), 1.dp.toPx(), 9.dp.toPx(), colors.shadow.toArgb())
    }

    val edge = Brush.linearGradient(
        0f to Color(0x910E1A61), 0.18f to Color(0xA3FFFFFF), 0.25f to Color(0x4708284A),
        0.46f to Color(0xBFFFFFFF), 0.61f to Color(0x7A0A3279), 0.77f to Color(0xADFFFFFF), 1f to Color(0x24142452),
        start = Offset(0f, 35f), end = Offset(100f, 65f),
    )
    val reflection = Brush.linearGradient(
        0f to Color(0xABFFFFFF), 0.34f to Color(0x91FFFFFF), 0.345f to Color(0x48FFFFFF),
        0.59f to Color(0x90FFFFFF), 1f to Color(0x09FFFFFF),
        end = Offset(80f, 100f),
    )

    val rim = Stroke(1f)

    onDrawBehind {
        drawRect(background)
        drawRect(glow)
        scale(width / 354f, height / 177f, pivot = Offset.Zero) {
            waves.forEachIndexed { index, wave ->
                drawPath(wave, colors.line, alpha = 0.09f + index * 0.009f, style = waveStroke)
            }
        }

        translate(left, top) {
            scale(unit, pivot = Offset.Zero) {
                drawIntoCanvas { it.nativeCanvas.drawPath(vault.asAndroidPath(), shadow) }
                for (offset in 8 downTo 2 step 2) {
                    translate(top = offset.toFloat()) {
                        drawPath(vault, colors.metal)
                        drawPath(vault, edge)
                    }
                }
                drawPath(vault, colors.metal)
                drawPath(vault, reflection)
                drawPath(vault, Color.White, alpha = 0.85f, style = rim)
            }
        }
    }
}
