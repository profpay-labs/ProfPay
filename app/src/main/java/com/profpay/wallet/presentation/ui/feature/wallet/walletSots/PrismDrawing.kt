package com.profpay.wallet.presentation.ui.feature.wallet.walletSots

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight

private fun path(data: String) = PathParser().parsePathString(data).toPath()

// Лицевая грань занимает 132 × 116. Торец выступает за неё вниз и не смещает центр цифры.
private val face = path(
    "M43 3H89C97 3 102 5.9 106.3 13.4L126.1 47.6Q132.1 58 126.1 68.4L106.3 102.6" +
        "C102 110.1 97 113 89 113H43C35 113 30 110.1 25.7 102.6L5.9 68.4Q-.1 58 5.9 47.6" +
        "L25.7 13.4C30 5.9 35 3 43 3Z",
)
private const val Side = "M3 58v22q0 5 3 10l20 35q5 10 17 10h46q12 0 17-10l20-35q3-5 3-10V58"
private val wall = path(Side + "L66 91Z")
private val edges = path(Side + "M31 109v21m69-21v21")
private val ridge = path("M3 58Q3 63 6 68L26 103Q32 113 43 113H89Q100 113 106 103L126 68Q129 63 129 58")
private val reflection = path("M-2 0H82L26 112H-2Z")
private val streak = path("M106 4h13L61 115H48Z")
private val glint = path("M29 5 95 3 34 9 3 51Z")
private val contour = path("M-150 -59L-51 -103Q-35 -110 -20 -103L148 -26Q165 -17 148 -8L32 58Q18 65 3 58L-150 -39Q-167 -50 -150 -59Z")

internal fun Modifier.prismContours(dark: Boolean) = drawWithCache {
    val line = if (dark) Color(0xFFA6F9E3) else Color(0xFF98D4FF)
    val stroke = Stroke(0.65f)

    onDrawBehind {
        scale(size.width / 360f, size.height / 265f, Offset.Zero) {
            translate(180f, 208f) {
                repeat(9) { i ->
                    scale(1f + i * 0.083f, pivot = Offset.Zero) {
                        drawPath(contour, line, alpha = 0.15f - i * 0.017f, style = stroke)
                    }
                }
            }
        }
    }
}

internal fun Modifier.prismGlass(dark: Boolean, selection: () -> Float) = drawWithCache {
    val shine = if (dark) Color(0xFFCEFFF0) else Color(0xFFD5FAFF)
    val tint = if (dark) Color(0x99157C70) else Color(0x992654D5)
    val side = if (dark) Color(0xA66EE9CD) else Color(0xA692C8FF)

    val facetLight = Brush.linearGradient(
        0f to Color(0xD9FFFFFF), 0.31f to Color(0x2EFFFFFF), 0.33f to Color(0x1AFFFFFF),
        0.76f to Color(0x05FFFFFF), 1f to Color(0x6BFFFFFF),
        start = Offset(3f, 14f), end = Offset(129f, 95f),
    )

    val refraction = Brush.horizontalGradient(
        0f to Color(0xBFFFFFFF), 0.025f to Color(0x3DFFFFFF), 0.194f to Color(0x73071042),
        0.228f to Color(0xADFFFFFF), 0.25f to Color(0x29FFFFFF), 0.49f to Color(0x00FFFFFF),
        0.747f to Color(0x40030D31), 0.765f to Color(0xE6FFFFFF), 0.79f to Color(0x0DFFFFFF),
        0.95f to Color(0x4D000D48), 1f to Color(0xB3FFFFFF),
        startX = 3f, endX = 129f,
    )

    val ridgeStroke = Stroke(0.8f)
    val edgeStroke = Stroke(1.15f)
    val rim = Stroke(1.7f)

    onDrawBehind {
        val lift = selection()
        scale(size.width / 132f, size.height / 116f, Offset.Zero) {
            drawPath(wall, lerp(side, shine.copy(alpha = 0.9f), lift))
            drawPath(wall, refraction)

            repeat(4) { i ->
                translate(top = 4f * i) { drawPath(ridge, shine, alpha = 0.27f, style = ridgeStroke) }
            }

            drawPath(edges, shine, alpha = 0.88f, style = edgeStroke)
            drawPath(face, lerp(tint, shine.copy(alpha = 0.96f), lift))
            drawPath(face, facetLight)
            drawPath(face, lerp(shine, Color.White, lift), style = rim)
            scale(0.94f, pivot = Offset(66f, 58f)) {
                drawPath(face, shine, alpha = 0.62f, style = ridgeStroke)
            }

            clipPath(face) {
                drawPath(reflection, Color(0x15FFFFFF))
                drawPath(streak, Color(0x0EFFFFFF))
                drawPath(glint, Color(0x8AFFFFFF))
            }
        }
    }
}

internal fun Modifier.sotBackground(color: Color) = drawWithCache {
    onDrawBehind {
        scale(size.width / 132f, size.height / 116f, Offset.Zero) { drawPath(face, color) }
    }
}

@Composable
internal fun Modifier.sotDigit(number: Int, sizeFraction: Float, color: () -> Color): Modifier {
    val typeface = LocalFontFamilyResolver.current.resolve(MaterialTheme.typography.bodyLarge.fontFamily, FontWeight.SemiBold)

    return drawWithCache {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface.value as Typeface
            textSize = size.height * sizeFraction
        }
        val outline = android.graphics.Path()
        val label = number.toString()
        paint.getTextPath(label, 0, label.length, 0f, 0f, outline)

        // У цифр разные боковые поля и выносы. Центрируем сам контур, а не строку текста.
        val digit: Path = outline.asComposePath()
        digit.translate(size.center - digit.getBounds().center)
        onDrawBehind { drawPath(digit, color()) }
    }
}

internal fun Modifier.receiveContours(dark: Boolean) = drawWithCache {
    val light = if (dark) Color(0xFF286455) else Color(0xFF537FFF)
    val glow = Brush.radialGradient(listOf(light, Color.Transparent), size.center, size.width * 0.84f)
    val scale = size.width / 287f
    val stroke = Stroke(width = 0.215f)
    val fade = Brush.verticalGradient(
        0f to Color.Transparent, 0.23f to Color.White,
        0.77f to Color.White, 1f to Color.Transparent,
        startY = -7f, endY = 123f,
    )

    onDrawBehind {
        drawCircle(glow, radius = size.width * 0.84f)
        repeat(24) { i ->
            rotate(i * 0.94f - 10f) {
                val factor = (2.67f + i * 0.068f) * scale
                translate(center.x - 66 * factor, center.y - 58 * factor) {
                    scale(factor, pivot = Offset.Zero) {
                        drawPath(face, fade, alpha = 0.32f - i * 0.01f, style = stroke)
                    }
                }
            }
        }
    }
}
