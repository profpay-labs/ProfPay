package com.profpay.feature.settings.presentation.security.components

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
fun SecurityLayout(
    frame: SettingsFrame,
    header: @Composable () -> Unit,
    sectionSpacing: Dp = 23.dp,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.(compact: Boolean, available: Dp) -> Unit,
) {
    SecurityFrame(frame, header) { compact, available, inset ->
        Column(
            modifier = Modifier.securityScroll(scrollState, inset, frame.bottomPadding),
            verticalArrangement = Arrangement.spacedBy(sectionSpacing),
        ) {
            content(compact, available)
        }
    }
}

@Composable
fun Modifier.securityScroll(scrollState: ScrollState, inset: Dp, bottomPadding: Dp): Modifier =
    fillMaxWidth()
        .verticalScroll(scrollState)
        .settingsNavigationPadding(bottomPadding)
        .padding(start = inset, end = inset, top = 9.dp, bottom = 22.dp)

@Composable
fun SecurityFrame(
    frame: SettingsFrame,
    header: @Composable () -> Unit,
    content: @Composable (compact: Boolean, available: Dp, inset: Dp) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val window = LocalActivity.current?.window
    val view = LocalView.current

    // Здесь шапка продолжает фон экрана. На соседних экранах у строки состояния тёмный фон.
    LifecycleResumeEffect(window, view, colors.isGraphite) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = !colors.isGraphite

        onPauseOrDispose { bars?.isAppearanceLightStatusBars = false }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        header()
        frame.notice()

        BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            val compact = this.maxWidth < 355.dp
            val inset = if (compact) 13.dp else 17.dp
            val available = (this.maxWidth - inset * 2) / LocalDensity.current.fontScale

            content(compact, available, inset)
        }
    }
}

@Composable
internal fun Modifier.settingsNavigationPadding(bottomPadding: Dp): Modifier =
    windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = bottomPadding)))
