package com.profpay.core.ui.components.sot

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontWeight

// Лицевая грань занимает 132 × 116. Торец выступает за неё вниз и не смещает центр цифры.
fun sotFacePath(): Path = PathParser().parsePathString(
    "M43 3H89C97 3 102 5.9 106.3 13.4L126.1 47.6Q132.1 58 126.1 68.4L106.3 102.6" +
        "C102 110.1 97 113 89 113H43C35 113 30 110.1 25.7 102.6L5.9 68.4Q-.1 58 5.9 47.6" +
        "L25.7 13.4C30 5.9 35 3 43 3Z",
).toPath()

private val face = sotFacePath()

fun Modifier.sotBackground(color: Color) = drawWithCache {
    onDrawBehind {
        scale(size.width / 132f, size.height / 116f, Offset.Zero) { drawPath(face, color) }
    }
}

@Composable
fun Modifier.sotDigit(number: Int, sizeFraction: Float, color: () -> Color): Modifier {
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
