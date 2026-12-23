package com.profpay.wallet.presentation.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.profpay.wallet.presentation.ui.theme.isGraphite

private val IconSize = 24.dp
private val LabelGap = 9.dp
private val TabEasing = CubicBezierEasing(0.22f, 0.8f, 0.25f, 1f)
private val BlueSelection = Brush.linearGradient(listOf(Color(0xFF3C72FA), Color(0xFF184BD3)))
private val MintSelection = Brush.linearGradient(listOf(Color(0xFFA0F7D8), Color(0xFF66DEB6)))

@Composable
internal fun WalletBottomBar(
    selectedTab: BottomBarTab?,
    modifier: Modifier = Modifier,
    onSelected: (BottomBarTab) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shadow = if (colors.isGraphite) Color.Black else Color(0x701A3767)
    val border = if (colors.isGraphite) BorderStroke(1.dp, colors.outlineVariant) else null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .shadow(8.dp, CircleShape, ambientColor = shadow, spotColor = shadow),
            shape = CircleShape,
            color = if (colors.isGraphite) Color(0xFF191E22) else colors.surface,
            border = border,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(6.dp)) {
                val density = LocalDensity.current
                val measurer = rememberTextMeasurer()
                val style = MaterialTheme.typography.labelLarge
                val labelWidth = remember(measurer, style, density) {
                    val pixels = BottomBarTab.entries.maxOf { measurer.measure(it.title, style, maxLines = 1).size.width }
                    with(density) { pixels.toDp() }
                }

                // Как в макете, активная вкладка шире в 1,78 раза. Для крупного шрифта оставляем соседям по 48 dp.
                val limit = (this.maxWidth - 48.dp * 2).coerceAtLeast(this.maxWidth / 3)
                val contentWidth = IconSize + LabelGap + labelWidth
                val selectedWidth = maxOf(this.maxWidth * (1.78f / 3.78f), contentWidth + 28.dp).coerceAtMost(limit)
                val selectedWeight = selectedWidth * 2 / (this.maxWidth - selectedWidth).coerceAtLeast(1.dp)
                val labelSize = with(density) {
                    val scale = ((selectedWidth - IconSize - LabelGap - 12.dp) / labelWidth).coerceIn(0.5f, 1f)
                    (style.fontSize.toDp() * scale).toSp()
                }

                Row(Modifier.fillMaxWidth().selectableGroup()) {
                    val transition = updateTransition(selectedTab, label = "Вкладки кошелька")

                    BottomBarTab.entries.forEach { tab ->
                        val expansion by transition.animateFloat(
                            transitionSpec = { tween(320, easing = TabEasing) },
                            label = tab.title,
                        ) { current -> if (current == tab) 1f else 0f }

                        WalletTab(
                            tab = tab,
                            selected = selectedTab == tab,
                            expansion = expansion,
                            labelSize = labelSize,
                            modifier = Modifier.weight(1f + (selectedWeight - 1f) * expansion),
                            onClick = { onSelected(tab) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletTab(
    tab: BottomBarTab,
    selected: Boolean,
    expansion: Float,
    labelSize: TextUnit,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val gradient = if (colors.isGraphite) MintSelection else BlueSelection

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(CircleShape)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = tab.title },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = expansion
                    scaleX = 0.7f + 0.3f * expansion
                    scaleY = scaleX
                }
                .background(gradient, CircleShape),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(IconSize)) {
                Icon(
                    painterResource(tab.iconRes),
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer { alpha = 1f - expansion },
                    tint = colors.onSurfaceVariant,
                )
                Icon(
                    painterResource(tab.selectedIconRes),
                    contentDescription = null,
                    modifier = Modifier.graphicsLayer {
                        alpha = expansion
                        scaleX = 0.85f + 0.15f * expansion
                        scaleY = scaleX
                    },
                    tint = colors.onPrimary,
                )
            }

            AnimatedVisibility(
                visible = selected,
                enter = expandHorizontally(tween(175, easing = TabEasing), expandFrom = Alignment.Start) +
                    fadeIn(tween(120, delayMillis = 105)),
                exit = shrinkHorizontally(tween(190, easing = TabEasing), shrinkTowards = Alignment.Start) +
                    fadeOut(tween(65)),
            ) {
                Text(
                    text = tab.title,
                    modifier = Modifier.padding(start = LabelGap).clearAndSetSemantics { },
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = labelSize,
                    color = colors.onPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
