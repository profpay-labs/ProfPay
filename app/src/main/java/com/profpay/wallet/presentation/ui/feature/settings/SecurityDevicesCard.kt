package com.profpay.wallet.presentation.ui.feature.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun SecurityDevicesCard(compact: Boolean, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val gradient = if (dark) {
        Brush.linearGradient(0f to Color(0xFF122825), 0.67f to Color(0xFF1A443D), 1f to Color(0xFF276458))
    } else {
        Brush.linearGradient(0f to Color(0xFF102E82), 0.67f to Color(0xFF2356D6), 1f to Color(0xFF5688FF))
    }

    BoxWithConstraints(
        modifier = modifier.heightIn(min = 187.dp).background(gradient),
        contentAlignment = Alignment.CenterStart,
    ) {
        val largeText = maxWidth / LocalDensity.current.fontScale < 255.dp
        val artWidth = minOf(maxWidth * if (largeText) 0.30f else 0.415f, 164.dp)
        val inset = if (compact) 15.dp else 20.dp

        DevicesIllustration(Modifier.align(Alignment.CenterEnd).width(artWidth))

        Column(Modifier.padding(start = inset, end = artWidth, top = 21.dp, bottom = 21.dp)) {
            Text(
                text = "Активные устройства",
                modifier = Modifier.widthIn(max = 182.dp),
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
                fontSize = if (compact) 21.sp else 23.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = if (compact) 24.sp else 26.sp,
                letterSpacing = (-0.7).sp,
            )

            Text(
                text = "Новые входы в профиль и резервный файл",
                modifier = Modifier.padding(top = 8.dp).widthIn(max = 177.dp),
                color = if (dark) Color(0xFFBCE6DA) else Color(0xFFE0EAFF),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = if (compact) 12.sp else 13.sp,
                lineHeight = if (compact) 17.sp else 19.sp,
            )

            Row(
                modifier = Modifier.padding(top = 17.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = "Управлять",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
                Icon(painterResource(R.drawable.pp_forward), null, Modifier.size(18.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun DevicesIllustration(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val opening = remember { Animatable(0f) }

    LaunchedEffect(opening) {
        opening.animateTo(1f, tween(460))
    }

    Spacer(
        modifier.aspectRatio(154f / 158f).drawWithCache {
            val light = if (dark) Color(0xFFB5FFE5) else Color(0xFFDCEAFF)
            val rim = if (dark) Color(0xFF98E3CF) else Color(0xFFB0CEFF)
            val base = if (dark) Color(0xFF419D8A) else Color(0xFF5381F2)
            val edge = if (dark) Color(0xFF185345) else Color(0xFF153EA1)
            val display = if (dark) Color(0xFF1C3E37) else Color(0xFFEFF5FF)

            val back = Brush.linearGradient(listOf(base, edge), Offset(76f, 26f), Offset(114f, 115f))
            val frame = Brush.linearGradient(listOf(Color.White, rim, base), Offset(31f, 29f), Offset(95f, 115f))
            val glass = Brush.linearGradient(listOf(display, rim), Offset(35f, 21f), Offset(88f, 135f))
            val badge = Brush.linearGradient(listOf(base, edge), Offset(0f, 1f), Offset(39f, 53f))

            fun path(data: String) = PathParser().parsePathString(data).toPath()

            val highlight = path("M37 67 83 23H69L36 54Z")
            val cell = path("M64 55 83 66v21L64 98 45 87V66Z")
            val lock = path("M58.6 74v-3a4.4 4.4 0 1 1 8.8 0v3M63 78.4v2.7")
            val shield = path("M23 1C30 6 37 9 46 10V25Q45 43 23 53Q1 43 0 25V10C9 9 16 6 23 1Z")
            val facet = path("M23 5C29 9 36 12 42 13V25Q40 40 23 49Z")
            val check = path("M13 26l7 7 13-15")
            val outline = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val ringRadii = floatArrayOf(61f, 69f, 77f)

            // Обе темы используют одну систему координат. При открытии раскрываются только телефоны и щит.
            onDrawBehind {
                val remaining = 1f - opening.value
                scale(size.width / 154f, pivot = Offset.Zero) {
                    for (radius in ringRadii) {
                        drawCircle(light, radius, Offset(81f, 79f), alpha = 0.22f, style = Stroke(0.7f))
                    }

                    rotate(13f - 10f * remaining, Offset(99f, 74f)) {
                        val body = Size(53f, 97f)
                        val corner = CornerRadius(10f)

                        drawRoundRect(edge, Offset(75f, 24f), body, corner)
                        drawRoundRect(base, Offset(72f, 22f), body, corner)
                        drawRoundRect(rim, Offset(72f, 22f), body, corner, style = Stroke(1f))
                        drawRoundRect(back, Offset(76f, 26f), Size(45f, 89f), CornerRadius(7f))
                        drawCircle(light, 1.5f, Offset(98.5f, 30f))

                        drawLine(light, Offset(108f, 38f), Offset(86f, 104f), 7f, alpha = 0.08f)
                        drawLine(light, Offset(112f, 48f), Offset(98f, 90f), 7f, alpha = 0.08f)
                    }

                    rotate(-12f + 9f * remaining, Offset(63f, 77f)) {
                        val body = Size(64f, 122f)
                        val corner = CornerRadius(13f)

                        drawRoundRect(edge, Offset(34f, 20f), body, corner)
                        drawRoundRect(frame, Offset(31f, 17f), body, corner)
                        drawRoundRect(light, Offset(31f, 17f), body, corner, style = Stroke(1.2f))
                        drawRoundRect(glass, Offset(35f, 21f), Size(56f, 114f), CornerRadius(10f))
                        drawRoundRect(edge, Offset(35f, 21f), Size(56f, 114f), CornerRadius(10f), style = outline)
                        drawCircle(edge, 1.9f, Offset(63f, 27f))
                        drawLine(edge, Offset(56f, 130f), Offset(71f, 130f), 1.5f, StrokeCap.Round)

                        drawPath(highlight, Color.White, alpha = 0.26f)
                        drawPath(cell, edge, alpha = 0.18f, style = Stroke(1f))
                        drawRoundRect(edge, Offset(55.3f, 74f), Size(15.4f, 11.5f), CornerRadius(3f), style = outline)
                        drawPath(lock, edge, style = outline)
                    }

                    translate(81f, 83f + remaining * 10f) {
                        rotate(7f, Offset(23f, 25f)) {
                            drawPath(shield, badge)
                            drawPath(shield, light, style = Stroke(2.4f))
                            drawPath(facet, light, alpha = 0.15f)
                            drawPath(check, Color.White, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
            }
        },
    )
}
