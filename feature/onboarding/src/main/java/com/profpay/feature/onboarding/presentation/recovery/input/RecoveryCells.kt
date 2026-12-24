package com.profpay.feature.onboarding.presentation.recovery.input

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import com.profpay.core.ui.components.sot.sotDigit
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun RecoveryCells(
    phrase: RecoveryPhrase,
    enabled: Boolean,
    maxCellWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val columns = minOf(6, phrase.size / 3)
    val rows = (phrase.size + columns - 1) / columns

    BoxWithConstraints(modifier.selectableGroup(), contentAlignment = Alignment.Center) {
        val step = minOf(maxCellWidth, this.maxWidth / (columns + 0.5f))
        val rowHeight = step * 0.87f
        val dark = MaterialTheme.colorScheme.isGraphite
        val ink = if (dark) Color(0xFF096254) else Color(0xFF194BD8)
        val invalidInk = MaterialTheme.colorScheme.error

        Spacer(Modifier.height(rowHeight * rows + step * 0.34f))

        repeat(phrase.size) { index ->
            val selected = index == phrase.active
            val filled = phrase.isComplete(index)
            val invalid = phrase.isInvalid(index)

            val row = index / columns
            val x = index % columns - (columns - 1) / 2f + if (row % 2 == 0) -0.25f else 0.25f
            val y = row - (rows - 1) / 2f

            val lift = animateFloatAsState(if (selected) 1f else 0f, tween(240), label = "RecoveryCellLift")
            val fill = animateFloatAsState(if (filled) 1f else 0f, tween(200), label = "RecoveryCellFill")

            Box(
                modifier = Modifier
                    .offset(step * x, rowHeight * y)
                    .size(step, rowHeight)
                    .graphicsLayer {
                        val raised = lift.value
                        translationY = -size.height * 0.035f * raised
                        scaleX = 1f + 0.035f * raised
                        scaleY = scaleX
                    }.selectable(
                        selected = selected,
                        interactionSource = null,
                        indication = null,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { phrase.select(index) },
                    ).clearAndSetSemantics {
                        contentDescription = "Слово № ${index + 1}"
                        stateDescription = when {
                            invalid -> "Проверьте слово"
                            filled -> "Введено"
                            else -> "Не заполнено"
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Spacer(
                    Modifier
                        .fillMaxSize()
                        .recoveryGlass(dark, invalid, { lift.value }, { fill.value })
                        .sotDigit(index + 1, 0.34f) {
                            if (invalid) invalidInk else lerp(Color.White, ink, maxOf(fill.value, lift.value))
                        },
                )
            }
        }
    }
}

private fun Modifier.recoveryGlass(
    dark: Boolean,
    invalid: Boolean,
    lift: () -> Float,
    fill: () -> Float,
) = drawWithCache {
    val ice = if (dark) Color(0xFFB6FFEB) else Color(0xFFDCEFFF)
    val tint = if (dark) Color(0xFF8BF0D7) else Color(0xFFB6D6FF)
    val edge = if (dark) Color(0xFF2C957D) else Color(0xFF5E92FF)
    val invalidFill = if (dark) Color(0xFF4A282F) else Color(0xFFFFEBEE)

    val stroke = Stroke(1.7f)
    val border = Stroke(2.4f)

    val glass = Path().apply {
        moveTo(-8f, -44f)
        quadraticTo(0f, -49f, 8f, -44f)
        lineTo(34f, -29f)
        quadraticTo(41f, -25f, 41f, -16f)
        lineTo(41f, 16f)
        quadraticTo(41f, 25f, 34f, 29f)
        lineTo(8f, 44f)
        quadraticTo(0f, 49f, -8f, 44f)
        lineTo(-34f, 29f)
        quadraticTo(-41f, 25f, -41f, 16f)
        lineTo(-41f, -16f)
        quadraticTo(-41f, -25f, -34f, -29f)
        close()
    }

    val reflection = Path().apply {
        moveTo(-39f, -15f)
        quadraticTo(-39f, -23f, -32f, -27f)
        lineTo(-4f, -42f)
        quadraticTo(0f, -45f, 5f, -43f)
        lineTo(15f, -37f)
        lineTo(-30f, 28f)
        quadraticTo(-39f, 24f, -39f, 15f)
        close()

        moveTo(20f, -34f)
        lineTo(26f, -31f)
        lineTo(-18f, 34f)
        lineTo(-24f, 31f)
        close()
    }

    val frost = Brush.linearGradient(listOf(ice, tint, edge), Offset(-14f, -41f), Offset(18f, 47f))
    val pearl = Brush.linearGradient(listOf(Color.White, Color.White, tint), Offset(-22f, -42f), Offset(30f, 46f))
    val rim = Brush.horizontalGradient(listOf(ice, edge, ice, edge), -41f, 41f)

    val ratio = size.width / 94f

    val drawCell: DrawScope.(Float, Float) -> Unit = if (invalid) {
        { focus, _ ->
            drawPath(glass, invalidFill)
            drawPath(glass, Color(0xFFFF8999), style = if (focus > 0.5f) border else stroke)
        }
    } else {
        { focus, opacity ->
            drawPath(glass, ice.copy(alpha = 0.11f))
            drawPath(glass, ice.copy(alpha = 0.48f), style = stroke)

            if (opacity > 0f) {
                translate(top = 3f) { drawPath(glass, rim, alpha = opacity) }
                drawPath(glass, frost, alpha = opacity)
                drawPath(glass, pearl, alpha = focus)
                drawPath(glass, ice, alpha = opacity, style = stroke)
                drawPath(reflection, Color.White, alpha = 0.21f * opacity)

                scale(0.89f, 0.89f, Offset.Zero) {
                    drawPath(glass, lerp(ice, edge, focus), alpha = opacity * 0.66f, style = stroke)
                }
            }
        }
    }

    onDrawBehind {
        translate(size.width / 2, size.height / 2) {
            scale(ratio, ratio, Offset.Zero) {
                val focus = lift()
                drawCell(focus, maxOf(focus, fill()))
            }
        }
    }
}
