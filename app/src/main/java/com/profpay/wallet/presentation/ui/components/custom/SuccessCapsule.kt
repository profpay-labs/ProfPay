package com.profpay.wallet.presentation.ui.components.custom

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.delay

internal class SuccessCapsules {
    val state = SnackbarHostState()
    var heightPx by mutableIntStateOf(0)
    var inSheet by mutableStateOf(false)
}

internal val LocalSuccessHost = staticCompositionLocalOf<SuccessCapsules?> { null }

// Резервируем место под фактическую высоту капсулы, в том числе при крупном шрифте.
@Composable
internal fun successCapsuleInset(): Dp {
    val host = LocalSuccessHost.current ?: return 0.dp
    val target = with(LocalDensity.current) {
        if (!host.inSheet && host.heightPx > 0) host.heightPx.toDp() + 20.dp else 0.dp
    }
    val space by animateDpAsState(target, tween(220), label = "Отступ под уведомление")
    return space
}

@Composable
internal fun SuccessCapsuleSpace() {
    Spacer(Modifier.height(successCapsuleInset()))
}

internal suspend fun SnackbarHostState.showSuccess(message: String, onOpen: (() -> Unit)? = null) {
    val result = showSnackbar(
        message = message,
        actionLabel = if (onOpen == null) null else "Открыть",
        duration = SnackbarDuration.Indefinite,
    )

    if (result == SnackbarResult.ActionPerformed) onOpen?.invoke()
}

@Composable
internal fun SuccessCapsuleHost(host: SuccessCapsules, modifier: Modifier = Modifier) {
    val current = host.state.currentSnackbarData
    val accessibility = LocalAccessibilityManager.current

    LaunchedEffect(current) {
        if (current == null) return@LaunchedEffect
        val actionable = current.visuals.actionLabel != null
        val duration = if (actionable) 5_400L else 3_300L
        delay(
            accessibility?.calculateRecommendedTimeoutMillis(
                duration, containsIcons = true, containsText = true, containsControls = actionable,
            ) ?: duration,
        )
        current.dismiss()
    }

    if (host.inSheet) return

    CapsuleContent(
        current = current,
        modifier = modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, top = 62.dp)
            .widthIn(max = 480.dp)
            .onSizeChanged { host.heightPx = it.height },
    )
}

// Модальное окно находится над основным экраном. Переносим в него ту же капсулу и сохраняем таймер.
@Composable
internal fun SheetSuccessCapsule(modifier: Modifier = Modifier) {
    val host = LocalSuccessHost.current ?: return
    DisposableEffect(host) {
        host.inSheet = true
        onDispose { host.inSheet = false }
    }

    CapsuleContent(host.state.currentSnackbarData, modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CapsuleContent(current: SnackbarData?, modifier: Modifier) {
    AnimatedContent(
        targetState = current,
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            val enter = fadeIn(tween(160)) + slideInVertically(tween(300)) { -it / 3 } +
                expandHorizontally(tween(320), expandFrom = Alignment.CenterHorizontally, initialWidth = { it / 6 })
            val exit = fadeOut(tween(140)) + slideOutVertically(tween(180)) { -it / 4 } +
                scaleOut(tween(180), targetScale = .9f)
            (enter togetherWith exit).using(null)
        },
        label = "Успешное действие",
    ) { notice ->
        if (notice == null) return@AnimatedContent

        val swipe = rememberSwipeToDismissBoxState()
        LaunchedEffect(swipe.currentValue) {
            if (swipe.currentValue != SwipeToDismissBoxValue.Settled) notice.dismiss()
        }

        SwipeToDismissBox(state = swipe, backgroundContent = {}) {
            SuccessCapsule(notice)
        }
    }
}

@Composable
private fun SuccessCapsule(notice: SnackbarData) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val ink = if (dark) Color(0xFF062B25) else Color.White
    val accent = if (dark) Color(0xFF084537) else Color(0xFF9AF7D3)
    val action = notice.visuals.actionLabel

    Surface(
        modifier = Modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            dismiss {
                notice.dismiss()
                true
            }
        },
        shape = CircleShape,
        color = if (dark) Color(0xFFA3F6D9) else Color(0xFF122039),
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .clickable(onClickLabel = "Закрыть уведомление", onClick = notice::dismiss)
                .heightIn(min = 52.dp)
                .padding(start = 8.dp, end = if (action == null) 19.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SuccessCheck(dark)

            Text(
                text = notice.visuals.message,
                modifier = Modifier.weight(1f, fill = false).padding(start = 10.dp, top = 9.dp, bottom = 9.dp),
                color = ink,
                style = MaterialTheme.typography.bodyLarge,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )

            if (action != null) {
                Spacer(Modifier.width(10.dp))
                Spacer(Modifier.width(1.dp).height(17.dp).background(accent.copy(alpha = .34f)))
                Row(
                    modifier = Modifier.clickable(onClick = notice::performAction)
                        .heightIn(min = 48.dp).padding(start = 10.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(action, color = accent, style = MaterialTheme.typography.bodyLarge, fontSize = 15.sp)
                    Icon(painterResource(R.drawable.pp_send), null, Modifier.padding(start = 5.dp).size(17.dp), accent)
                }
            }
        }
    }
}

@Composable
private fun SuccessCheck(dark: Boolean) {
    val progress = remember { Animatable(0f) }
    val color = if (dark) Color(0xFFE1FFF5) else Color(0xFF09372C)

    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(340, delayMillis = 160))
    }

    Box(
        Modifier.size(35.dp)
            .background(if (dark) Color(0xFF0D644F) else Color(0xFF8CF7CA), CircleShape)
            .drawWithCache {
                val tick = Path().apply {
                    moveTo(size.width * .28f, size.height * .5f)
                    lineTo(size.width * .44f, size.height * .66f)
                    lineTo(size.width * .74f, size.height * .34f)
                }
                val measure = PathMeasure().apply { setPath(tick, false) }
                val segment = Path()
                val stroke = Stroke(width = 2.45.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

                onDrawBehind {
                    segment.rewind()
                    measure.getSegment(0f, measure.length * progress.value, segment)
                    drawPath(segment, color, style = stroke)
                }
            },
    )
}
