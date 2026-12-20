package com.profpay.wallet.presentation.ui.theme

import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(@FontRes resource: Int, vararg weights: Int) = FontFamily(
    weights.map { weight ->
        Font(
            resId = resource,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

private val manrope = variableFamily(R.font.manrope_variable, 500, 740, 760, 780)
private val inter = variableFamily(R.font.inter_variable, 400, 435, 500, 580, 600, 700)

private fun manropeStyle(size: Int, weight: Int, tracking: Double) = TextStyle(
    fontFamily = manrope,
    fontSize = size.sp,
    fontWeight = FontWeight(weight),
    letterSpacing = tracking.em,
    lineHeight = when {
        size >= 24 -> 1.16.em
        size >= 18 -> 1.2.em
        else -> 1.25.em
    },
    lineBreak = if (size >= 18) LineBreak.Heading else LineBreak.Simple,
    fontFeatureSettings = "tnum",
)

private fun interStyle(size: Int, weight: Int) = TextStyle(
    fontFamily = inter,
    fontSize = size.sp,
    fontWeight = FontWeight(weight),
    letterSpacing = if (size <= 12) (-0.005).em else (-0.017).em,
    lineHeight = if (size <= 12) 1.33.em else 1.4.em,
    fontFeatureSettings = "tnum",
)

internal val WalletTypography = Typography(
    displayLarge = manropeStyle(32, 500, -0.034),
    displayMedium = manropeStyle(32, 760, -0.045),
    displaySmall = manropeStyle(28, 760, -0.045),
    headlineLarge = manropeStyle(28, 780, -0.034),
    headlineMedium = manropeStyle(26, 780, -0.034),
    headlineSmall = manropeStyle(24, 780, -0.034),
    titleLarge = manropeStyle(22, 780, -0.034),
    titleMedium = manropeStyle(20, 780, -0.034),
    titleSmall = manropeStyle(16, 740, -0.017),
    bodyLarge = interStyle(16, 580),
    bodyMedium = interStyle(14, 435),
    bodySmall = interStyle(14, 580),
    labelLarge = manropeStyle(14, 740, -0.017),
    labelMedium = interStyle(12, 580),
    labelSmall = interStyle(12, 435),
)

internal val Typography.sectionTitle: TextStyle get() = titleMedium.copy(fontSize = 18.sp)
internal val Typography.listTitle: TextStyle get() = bodyLarge.copy(fontSize = 15.sp)
internal val Typography.paragraph: TextStyle get() = bodyMedium.copy(fontSize = 15.sp)
internal val Typography.detail: TextStyle get() = bodyMedium.copy(fontSize = 13.sp)
internal val Typography.detailStrong: TextStyle get() = bodySmall.copy(fontSize = 13.sp)
internal val Typography.compactAction: TextStyle get() = titleSmall.copy(fontSize = 15.sp)
internal val Typography.inlineAction: TextStyle get() = labelLarge.copy(fontSize = 13.sp)

enum class LocalFontSize(
    val fS: TextUnit,
) {
    ExtraSmall(12.sp),
    Small(14.sp),
    Medium(16.sp),
    Large(20.sp),
    ExtraLarge(22.sp),
    Huge(24.sp),
    XLarge(32.sp),
    XXLarge(40.sp),
}
