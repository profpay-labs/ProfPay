package com.profpay.wallet.presentation.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R

@OptIn(ExperimentalTextApi::class)
private val inter = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(
            resId = R.font.inter_variable,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

private fun style(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = inter,
    fontSize = size.sp,
    fontWeight = weight,
    letterSpacing = (if (size >= 20) -0.65 else -0.18).sp,
    fontFeatureSettings = "tnum",
)

internal val WalletTypography = Typography(
    displayLarge = style(32, FontWeight.Normal),
    displayMedium = style(32, FontWeight.SemiBold),
    displaySmall = style(28, FontWeight.Normal),
    headlineLarge = style(28, FontWeight.SemiBold),
    headlineMedium = style(24, FontWeight.Normal),
    headlineSmall = style(24, FontWeight.SemiBold),
    titleLarge = style(20, FontWeight.Normal),
    titleMedium = style(20, FontWeight.SemiBold),
    titleSmall = style(16, FontWeight.Normal),
    bodyLarge = style(16, FontWeight.SemiBold),
    bodyMedium = style(14, FontWeight.Normal),
    bodySmall = style(14, FontWeight.SemiBold),
    labelLarge = style(12, FontWeight.Normal),
    labelMedium = style(12, FontWeight.SemiBold),
    labelSmall = style(11, FontWeight.Normal),
)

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
