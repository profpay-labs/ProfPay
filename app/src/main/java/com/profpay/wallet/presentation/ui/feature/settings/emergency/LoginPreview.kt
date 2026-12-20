package com.profpay.wallet.presentation.ui.feature.settings.emergency

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun LoginPreview(second: Boolean, compact: Boolean, onSelect: (Boolean) -> Unit) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val position = animateFloatAsState(if (second) 1f else 0f, tween(280), label = "Положение вкладки PIN")

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (compact) 4.dp else 10.dp)) {
        Box(
            Modifier.fillMaxWidth().background(Color(0x43071838), RoundedCornerShape(16.dp)).padding(4.dp),
        ) {
            Box(Modifier.matchParentSize()) {
                Spacer(
                    Modifier
                        .fillMaxWidth(.5f)
                        .fillMaxHeight()
                        .graphicsLayer { translationX = direction * size.width * position.value }
                        .background(Color.White, RoundedCornerShape(12.dp)),
                )
            }

            Row(Modifier.fillMaxWidth().selectableGroup()) {
                LoginTab("Основной PIN", R.drawable.pp_nav_wallet, !second, Modifier.weight(1f)) { onSelect(false) }
                LoginTab("Второй PIN", R.drawable.pp_hide, second, Modifier.weight(1f)) { onSelect(true) }
            }
        }

        val gap = if (compact) 12.dp else 20.dp
        Box(Modifier.fillMaxWidth().padding(horizontal = 5.dp).padding(top = gap, bottom = gap + 6.dp)) {
            val colors = MaterialTheme.colorScheme
            val backing = if (colors.isGraphite) Color(0xFF56897F) else Color.White

            for (layer in 2 downTo 1) {
                Spacer(
                    Modifier
                        .matchParentSize()
                        .offset(y = 8.dp * layer)
                        .padding(horizontal = 14.dp * layer)
                        .background(backing.copy(alpha = if (layer == 1) .6f else .26f), RoundedCornerShape(18.dp)),
                )
            }

            val end = if (colors.isGraphite) Color(0xFF233534) else Color(0xFFEFF5FF)
            AnimatedContent(
                targetState = second,
                transitionSpec = {
                    (fadeIn(tween(220, 60)) + slideInVertically(tween(260)) { it / 15 }) togetherWith fadeOut(tween(130))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(colors.surface, end)), RoundedCornerShape(20.dp)),
                label = "Пример входа",
            ) { previewSecond ->
                ProfileCard(previewSecond, compact)
            }
        }
    }
}

@Composable
private fun LoginTab(
    title: String,
    @DrawableRes icon: Int,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val color = when {
        !selected -> Color.White
        MaterialTheme.colorScheme.isGraphite -> Color(0xFF0C453C)
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), color)
        Text(title, style = MaterialTheme.typography.bodySmall, color = color, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ProfileCard(second: Boolean, compact: Boolean) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 19.dp, end = 6.dp)
            .padding(vertical = if (compact) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(painterResource(R.drawable.pp_settings_scan), null, Modifier.size(16.dp), colors.primary)
                Text("Пример входа", style = styles.labelMedium, color = colors.primary)
            }

            Text(
                if (second) "Второй профиль" else "Основной профиль",
                style = styles.titleMedium,
                fontSize = 19.sp,
                color = colors.onSurface,
            )
            Text(
                if (second) "Свои адреса и отдельная история" else "Все ваши основные кошельки",
                style = styles.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = colors.onSurfaceVariant,
            )
        }

        val dark = colors.isGraphite
        Box(
            modifier = Modifier
                .fillMaxWidth(.34f)
                .heightIn(min = if (compact) 80.dp else 96.dp)
                .rotate(-11f)
                .profileCrystal(second, dark),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (second) R.drawable.pp_hide else R.drawable.pp_nav_wallet),
                contentDescription = null,
                modifier = Modifier.size(35.dp),
                tint = Color.White,
            )
        }
    }
}

private fun Modifier.profileCrystal(second: Boolean, dark: Boolean) = drawWithCache {
    val light = when {
        second -> Color(0xFFCDC1FF)
        dark -> Color(0xFF77F5D6)
        else -> Color(0xFF7CBEFF)
    }
    val tint = when {
        second -> Color(0xFF806CEF)
        dark -> Color(0xFF137B66)
        else -> Color(0xFF214ED2)
    }

    val face = PathParser()
        .parsePathString(
            "M-21 -46H21Q27 -46 30 -41L51 -5Q54 0 51 5L30 41Q27 46 21 46H-21" +
                "Q-27 46 -30 41L-51 5Q-54 0 -51 -5L-30 -41Q-27 -46 -21 -46Z",
        ).toPath()
    val facet = PathParser().parsePathString("M-49 6L-19 -45H-2L-41 19ZM-35 30L8 -45H16L-30 38Z").toPath()
    val edge = Brush.horizontalGradient(
        0f to light, .21f to tint, .27f to Color.White, .42f to light, .72f to tint, .78f to light, 1f to tint,
        startX = -52f, endX = 52f,
    )
    val glass = Brush.linearGradient(listOf(Color.White, light, tint, light), Offset(-42f, -39f), Offset(50f, 60f))

    onDrawBehind {
        translate(center.x, center.y - 2.dp.toPx()) {
            scale(minOf(size.width / 137f, size.height / 121f), pivot = Offset.Zero) {
                repeat(2) { i ->
                    scale(1.16f + .14f * i, pivot = Offset.Zero) {
                        drawPath(face, tint.copy(.24f - i * .09f), style = Stroke(1f))
                    }
                }

                translate(top = 9f) {
                    drawPath(face, edge)
                    drawPath(face, Color.White.copy(.76f), style = Stroke(1.4f))
                }

                drawPath(face, glass)
                drawPath(face, Color.White, style = Stroke(2f))
                drawPath(facet, Color.White.copy(.29f))
                scale(.92f, pivot = Offset.Zero) {
                    drawPath(face, Color.White.copy(.56f), style = Stroke(1.2f))
                }
            }
        }
    }
}
