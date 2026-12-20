package com.profpay.wallet.presentation.ui.theme

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// Сначала уменьшаем шрифт до читаемого минимума, затем разрешаем перенос без потери цифр.
internal data class PreferSingleLine(
    val maxFontSize: TextUnit,
    val minFontSize: TextUnit = 12.sp,
) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        fun fits(size: TextUnit): Boolean {
            val layout = performLayout(constraints, text, size)
            return layout.lineCount == 1 && !layout.hasVisualOverflow
        }

        if (fits(maxFontSize)) return maxFontSize
        if (!fits(minFontSize)) return minFontSize

        // Ширина после округления до пикселей зависит от шрифта и масштаба Android.
        var lower = minFontSize.toPx()
        var upper = maxFontSize.toPx()
        while (upper - lower > 0.5f) {
            val middle = (lower + upper) / 2f
            if (fits(middle.toSp())) lower = middle else upper = middle
        }

        return lower.toSp()
    }
}
