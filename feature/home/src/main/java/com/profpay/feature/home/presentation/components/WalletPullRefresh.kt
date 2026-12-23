package com.profpay.feature.home.presentation.components

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletRefreshIndicator

private val PullThreshold = 104.dp
private val IndicatorSize = 50.dp
private val RefreshOffset = 54.dp
private val PullOffset = 65.dp

@Composable
fun WalletPullRefresh(
    refreshing: Boolean,
    onRefresh: () -> Boolean,
    content: @Composable () -> Unit,
) {
    val threshold = with(LocalDensity.current) { PullThreshold.toPx() }
    val haptics = LocalHapticFeedback.current
    val busy by rememberUpdatedState(refreshing)
    val request by rememberUpdatedState(onRefresh)
    val action = stringResource(R.string.home_refresh_balances)

    val pull = remember(threshold, haptics) {
        WalletPullConnection(threshold, enabled = { !busy }) {
            if (request()) {
                val feedback = if (Build.VERSION.SDK_INT >= 34) {
                    HapticFeedbackType.GestureThresholdActivate
                } else {
                    HapticFeedbackType.TextHandleMove
                }
                haptics.performHapticFeedback(feedback)
            }
        }
    }

    val offset by animateDpAsState(
        targetValue = if (refreshing) RefreshOffset else PullOffset * pull.progress,
        animationSpec = if (!refreshing && pull.progress > 0f) snap() else spring(stiffness = 420f),
        label = "WalletPullOffset",
    )

    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(pull)
            // Карточка баланса и пустая история сами не прокручиваются.
            .scrollable(rememberScrollableState { 0f }, Orientation.Vertical)
            .semantics {
                if (!refreshing) customActions = listOf(CustomAccessibilityAction(action, onRefresh))
            },
    ) {
        Column(Modifier.fillMaxSize().offset { IntOffset(0, offset.roundToPx()) }) {
            content()
        }

        if (offset > 0.dp) {
            val fraction = (offset / RefreshOffset).coerceIn(0f, 1f)
            WalletRefreshIndicator(
                refreshing = refreshing,
                progress = (offset / PullOffset).coerceIn(0f, 1f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, ((offset - IndicatorSize) / 2).roundToPx()) }
                    .size(IndicatorSize)
                    .graphicsLayer {
                        alpha = fraction
                        scaleX = 0.5f + fraction / 2
                        scaleY = scaleX
                    },
            )
        }
    }
}

private class WalletPullConnection(
    private val threshold: Float,
    private val enabled: () -> Boolean,
    private val onThreshold: () -> Unit,
) : NestedScrollConnection {
    private var distance by mutableFloatStateOf(0f)

    // После порога смещением управляет запрос. До отпускания пальца второй запуск запрещён.
    val progress: Float get() = if (distance == threshold) 0f else distance / threshold

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput || available.y >= 0f || distance == threshold) return Offset.Zero

        val delta = available.y.coerceAtLeast(-distance)
        distance += delta
        return Offset(0f, delta)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        // Список сначала прокручивается к началу. Жесту достаётся только остаток движения.
        if (source != NestedScrollSource.UserInput || available.y <= 0f || !enabled()) return Offset.Zero
        if (distance == threshold) return Offset(0f, available.y)

        distance = (distance + available.y).coerceAtMost(threshold)
        if (distance == threshold) onThreshold()
        return Offset(0f, available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (distance == 0f) return Velocity.Zero

        distance = 0f
        return Velocity(0f, available.y)
    }
}
