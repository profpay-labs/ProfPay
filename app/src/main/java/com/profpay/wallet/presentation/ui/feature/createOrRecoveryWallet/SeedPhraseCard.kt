package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotBackground
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotDigit
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun SeedPhraseCard(
    words: List<String>,
    revealed: Boolean,
    rowHeight: Dp,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = animateFloatAsState(if (revealed) 1f else 0f, tween(240), label = "RevealSeed")

    Surface(
        modifier = modifier.fillMaxWidth().animateContentSize(tween(240)),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        // При блокировке сразу убираем слова из UI и дерева доступности, без анимации исчезновения.
        if (revealed) {
            Column(
                Modifier.graphicsLayer {
                    alpha = progress.value
                    translationY = (1f - progress.value) * 10.dp.toPx()
                },
            ) {
                SeedWords(words, rowHeight)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    SeedTool("Скрыть", R.drawable.pp_hide, onHide, Modifier.weight(1f))
                    VerticalDivider(Modifier.height(22.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    SeedTool("Копировать", R.drawable.pp_copy, onCopy, Modifier.weight(1f))
                }
            }
        } else {
            ClosedSafe(onReveal, rowHeight)
        }
    }
}

@Composable
private fun ClosedSafe(onReveal: () -> Unit, rowHeight: Dp) {
    val colors = MaterialTheme.colorScheme
    val glow = if (colors.isGraphite) Color(0xFF194B42) else Color(0xFFDCEAFF)

    Column(
        // Высота совпадает с шестью рядами слов, разделителями и панелью действий.
        modifier = Modifier
            .heightIn(min = rowHeight * 6 + 66.dp)
            .drawWithCache {
                val light = Brush.radialGradient(
                    colors = listOf(glow, glow.copy(alpha = 0f)),
                    center = Offset(size.width / 2, size.height * 0.12f),
                    radius = size.width * 0.63f,
                )
                onDrawBehind { drawRect(light) }
            }
            .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        SeedLockArtwork(Modifier.height(rowHeight * 3.5f))

        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("12 слов скрыты", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                "Убедитесь, что рядом никого нет.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Button(
            onClick = onReveal,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(17.dp),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryContainer, contentColor = colors.primary),
        ) {
            Icon(painterResource(R.drawable.pp_eye), null, Modifier.size(22.dp))
            Text(
                "Показать слова",
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun SeedLockArtwork(modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    Image(
        painterResource(if (dark) R.drawable.seed_padlock_mint else R.drawable.seed_padlock_blue),
        contentDescription = null,
        modifier = modifier,
    )
}

@Composable
private fun SeedWords(words: List<String>, rowHeight: Dp) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        val columns = if (maxWidth >= 248.dp * LocalDensity.current.fontScale) 2 else 1

        Column {
            words.chunked(columns).forEachIndexed { row, group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    group.forEachIndexed { column, word ->
                        val index = row * columns + column + 1

                        Column(Modifier.weight(1f)) {
                            if (row > 0) HorizontalDivider(color = colors.outlineVariant)

                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = rowHeight)
                                    .clearAndSetSemantics { contentDescription = "$index. $word" },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                SeedIndex(index)
                                BasicText(
                                    text = word,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        color = colors.onSurface,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SeedIndex(number: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Spacer(
        modifier
            .size(30.dp, 27.dp)
            .sotBackground(colors.primaryContainer)
            .sotDigit(number, 0.49f) { colors.primary },
    )
}

@Composable
private fun SeedTool(label: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary

    Row(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), primary)
        BasicText(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(color = primary),
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 14.sp),
            maxLines = 1,
        )
    }
}
