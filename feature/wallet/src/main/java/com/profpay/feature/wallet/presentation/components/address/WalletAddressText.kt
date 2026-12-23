package com.profpay.feature.wallet.presentation.components.address

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Composable
fun WalletAddressText(address: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val highlight = SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold)
    val split = address.length / 2

    // Перенос нужен только при выводе. Для чтения вслух и копирования сохраняем исходную строку.
    val display = buildAnnotatedString {
        append(address.take(split))
        append('\n')
        append(address.drop(split))
        addStyle(highlight, 0, 5)
        addStyle(highlight, length - 5, length)
    }

    BasicText(
        text = display,
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = address },
        style = MaterialTheme.typography.bodyMedium.copy(
            color = colors.onBackground,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.045.em,
            textDirection = TextDirection.Ltr,
            lineHeight = 1.45.em,
            textAlign = TextAlign.Center,
        ),
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 20.sp),
        maxLines = 2,
    )
}
