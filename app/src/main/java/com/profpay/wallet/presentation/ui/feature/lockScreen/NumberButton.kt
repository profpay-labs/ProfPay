package com.profpay.wallet.presentation.ui.feature.lockScreen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

@Composable
internal fun NumberButton(number: Int, onClick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val ink = if (dark) Color(0xFF127361) else Color(0xFF224FCA)
    val interactions = remember { MutableInteractionSource() }
    val press = remember { Animatable(0f) }

    // Короткое касание может целиком попасть между двумя кадрами.
    LaunchedEffect(interactions) {
        interactions.interactions.filterIsInstance<PressInteraction.Press>().collectLatest {
            press.animateTo(1f, tween(70))
            press.animateTo(0f, tween(165))
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clickable(interactionSource = interactions, indication = null, role = Role.Button) { onClick(number) }
            .graphicsLayer {
                scaleX = 1f - 0.07f * press.value
                scaleY = scaleX
            }
            .drawWithCache {
                val glass = Brush.linearGradient(
                    if (dark) listOf(Color(0x24CBFFF0), Color(0x09E2FFF9))
                    else listOf(Color(0x36EFF6FF), Color(0x12BCD8FF)),
                )
                val edge = if (dark) Color(0x37C9FFF3) else Color(0x68D5E8FF)
                val glint = Brush.verticalGradient(listOf(edge.copy(alpha = edge.alpha / 3), Color.Transparent))
                val border = Stroke(1.dp.toPx())
                val highlight = Stroke(3.dp.toPx())
                val radius = size.minDimension / 2

                onDrawBehind {
                    drawCircle(glass)
                    drawCircle(glint, radius - highlight.width / 2, style = highlight)
                    drawCircle(edge, radius - border.width / 2, style = border)
                    drawCircle(Color.White, alpha = press.value)
                }
            },
    ) {
        BasicText(
            text = number.toString(),
            style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Medium),
            color = { lerp(Color.White, ink, press.value) },
            autoSize = TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 29.sp),
            maxLines = 1,
        )
    }
}
