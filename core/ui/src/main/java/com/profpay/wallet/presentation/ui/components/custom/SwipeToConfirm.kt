package com.profpay.wallet.presentation.ui.components.custom

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.ui.R
import com.profpay.wallet.presentation.ui.extensions.protectFromTapjacking
import com.profpay.wallet.presentation.ui.theme.PreferSingleLine
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val confirmThreshold = 0.87f

enum class SwipeStyle { Standard, OnGradient, Primary, CompactPrimary, Frosted }

@Composable
fun swipeGradient(): Brush = if (MaterialTheme.colorScheme.isGraphite) {
    Brush.linearGradient(listOf(Color(0xFFA0F7D8), Color(0xFF66DEB6)))
} else {
    Brush.linearGradient(listOf(Color(0xFF3C72FA), Color(0xFF184BD3)))
}

@Composable
fun SwipeToConfirm(
    enabled: Boolean,
    label: String,
    actionDescription: String,
    onConfirm: () -> Unit,
    onAccessibleConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    style: SwipeStyle = SwipeStyle.Standard,
) {
    val colors = MaterialTheme.colorScheme
    val primary = style == SwipeStyle.Primary
    val compactPrimary = style == SwipeStyle.CompactPrimary
    val inverted = style == SwipeStyle.OnGradient && colors.isGraphite
    val frosted = style == SwipeStyle.Frosted

    val thumbSize = if (primary || frosted) 56.dp else 49.dp
    val trackPadding = if (primary || frosted) 6.dp else 5.dp

    val ink = when {
        frosted && colors.isGraphite -> Color(0xFF086454)
        primary || compactPrimary || inverted -> colors.onPrimary
        else -> colors.primary
    }

    val gradient = swipeGradient()
    val track = when (style) {
        SwipeStyle.Frosted -> SolidColor(Color.White)
        SwipeStyle.Primary -> gradient
        SwipeStyle.CompactPrimary -> SolidColor(colors.primary)
        SwipeStyle.OnGradient -> SolidColor(if (inverted) Color(0xFF95F4CE) else Color(0xFFF7FAFF))
        SwipeStyle.Standard -> SolidColor(colors.primaryContainer)
    }

    val thumb = when {
        primary -> SolidColor(Color.White)
        compactPrimary || inverted -> SolidColor(ink)
        else -> gradient
    }

    val arrow = when {
        compactPrimary -> colors.primary
        primary -> if (colors.isGraphite) colors.onPrimary else colors.primary
        inverted -> Color(0xFF95F4CE)
        else -> colors.onPrimary
    }

    val confirm by rememberUpdatedState(onConfirm)
    val haptic = LocalHapticFeedback.current
    val swipeProgress = remember(enabled) { mutableFloatStateOf(0f) }
    val progress by swipeProgress
    val holding = remember(enabled) { mutableStateOf(false) }
    val animateHint by remember(enabled) {
        derivedStateOf { enabled && !holding.value && progress == 0f }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = thumbSize + trackPadding * 2)
            .protectFromTapjacking()
            .graphicsLayer { alpha = if (enabled) 1f else 0.65f }
            .background(track, CircleShape)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = actionDescription
                if (!enabled) {
                    disabled()
                } else {
                    val action = if (primary || compactPrimary || frosted) actionDescription else "Открыть подтверждение"
                    onClick(label = action) {
                        onAccessibleConfirm()
                        true
                    }
                }
            }.onKeyEvent {
                if (enabled &&
                    it.type == KeyEventType.KeyUp &&
                    (it.key == Key.Enter || it.key == Key.DirectionCenter || it.key == Key.Spacebar)
                ) {
                    onAccessibleConfirm()
                    true
                } else false
            }
            .focusable(enabled)
            .confirmationGesture(enabled, style, thumbSize + trackPadding * 2, swipeProgress, holding) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                confirm()
            }.padding(trackPadding),
        contentAlignment = Alignment.Center,
    ) {
        val travel = this.maxWidth - thumbSize
        val short = this.maxWidth < 276.dp && enabled && !primary && !compactPrimary
        val showHandle = enabled || compactPrimary || style == SwipeStyle.Standard

        BasicText(
            text = if (short) "Сдвиньте вправо" else label,
            style = MaterialTheme.typography.labelLarge.copy(color = ink, textAlign = TextAlign.Center),
            autoSize = PreferSingleLine(maxFontSize = if (primary) 16.sp else 14.sp, minFontSize = 11.sp),
            modifier = Modifier
                .then(
                    if (showHandle) {
                        when {
                            frosted -> Modifier.padding(start = thumbSize + 12.dp, end = 50.dp)
                            primary -> Modifier.padding(start = thumbSize + 6.dp, end = 55.dp)
                            compactPrimary -> Modifier.padding(start = thumbSize + 6.dp, end = 48.dp)
                            else -> Modifier.padding(start = thumbSize + 6.dp, end = 39.dp)
                        }
                    } else Modifier,
                )
                .graphicsLayer { alpha = (1f - 3f * progress).coerceAtLeast(0f) },
        )
        if (!showHandle) return@BoxWithConstraints

        SwipeHint(
            animate = animateHint,
            tint = ink,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 9.dp)
                .graphicsLayer { alpha = (1f - progress * progress) },
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(thumbSize)
                .graphicsLayer { translationX = travel.toPx() * progress }
                .background(thumb, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.pp_ui_forward), null, Modifier.size(25.dp),
                tint = arrow,
            )
        }
    }
}

private fun Modifier.confirmationGesture(
    enabled: Boolean,
    style: SwipeStyle,
    thumbEnd: Dp,
    progress: MutableFloatState,
    holding: MutableState<Boolean>,
    onConfirm: () -> Unit,
) = pointerInput(enabled, style) {
    if (!enabled) return@pointerInput

    coroutineScope {
        var reset: Job? = null
        awaitEachGesture {
            val down = awaitFirstDown()
            val travel = size.width - thumbEnd.toPx()
            val start = down.position
            if (travel <= 0f || start.x > thumbEnd.toPx()) return@awaitEachGesture

            val completed = dragConfirmation(down, travel, progress, holding) { reset?.cancel() }
                ?: return@awaitEachGesture

            if (completed) onConfirm()

            reset = launch { animateThumb(progress, completed) }
        }
    }
}

private suspend fun AwaitPointerEventScope.dragConfirmation(
    down: PointerInputChange,
    travel: Float,
    progress: MutableFloatState,
    holding: MutableState<Boolean>,
    onDragStart: () -> Unit,
): Boolean? {
    val start = down.position
    holding.value = true
    var valid: Boolean
    val released = try {
        val first = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            ?: return null
        onDragStart()

        valid = first.id == down.id
        progress.floatValue = ((first.position.x - start.x) / travel).coerceIn(0f, 1f)

        horizontalDrag(first.id) { change ->
            if (change.id != down.id || change.position.y !in 0f..size.height.toFloat()) valid = false

            progress.floatValue = ((change.position.x - start.x) / travel).coerceIn(0f, 1f)
            change.consume()
        }
    } finally {
        holding.value = false
    }

    // Подтверждаем только отпускание ползунка у правого края, без учёта скорости броска.
    val up = currentEvent.changes.singleOrNull()

    return released && valid && confirmedRelease(down, up, travel, size.height)
}

private suspend fun animateThumb(progress: MutableFloatState, completed: Boolean) {
    val target = if (completed) 1f else 0f
    val duration = if (completed) 110 else 230

    animate(progress.floatValue, target, animationSpec = tween(duration)) { value, _ ->
        progress.floatValue = value
    }
}

private fun confirmedRelease(
    down: PointerInputChange,
    up: PointerInputChange?,
    travel: Float,
    height: Int,
): Boolean = up != null &&
    up.id == down.id &&
    up.position.y in 0f..height.toFloat() &&
    up.position.x - down.position.x >= travel * confirmThreshold

@Composable
private fun SwipeHint(animate: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val wave = if (animate) rememberInfiniteTransition(label = "swipeHint") else null

    Row(modifier, horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
        repeat(3) { index ->
            val start = index * 160
            val pulse = wave?.animateFloat(
                initialValue = 0f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    keyframes {
                        durationMillis = 1650
                        0f at start using FastOutSlowInEasing
                        1f at (start + 300) using FastOutSlowInEasing
                        0f at (start + 680)
                    },
                ),
                label = "chevron$index",
            )

            Icon(
                painter = painterResource(R.drawable.pp_ui_right),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(19.dp).graphicsLayer {
                    val intensity = pulse?.value ?: 0f
                    val restingAlpha = 0.3f + index * 0.2f
                    alpha = restingAlpha + (1f - restingAlpha) * intensity
                    translationX = 1.7.dp.toPx() * intensity
                },
            )
        }
    }
}
