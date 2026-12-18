package com.profpay.wallet.presentation.ui.feature.smartList

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun AnimatedScrollToHideHeaderLazyColumn(
    header: @Composable () -> Unit,
    collapseHeader: Boolean,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    deals: LazyListScope.() -> Unit,
) {
    val list = rememberLazyListState()
    val expanded by remember(list) {
        derivedStateOf { !list.canScrollBackward || list.lastScrolledBackward }
    }

    BoxWithConstraints(modifier) {
        // На низком экране шапка должна прокручиваться вместе со сделками.
        val compact = (maxHeight - bottomPadding).value / LocalDensity.current.fontScale < 500f
        val sheet = if (compact) {
            Modifier
        } else {
            Modifier.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(MaterialTheme.colorScheme.background)
        }

        Column(Modifier.fillMaxSize()) {
            if (!compact) {
                AnimatedVisibility(
                    visible = !collapseHeader || expanded,
                    enter = expandVertically(tween(300)) + fadeIn(tween(350)),
                    exit = shrinkVertically(tween(300)) + fadeOut(tween(250)),
                ) {
                    header()
                }
            }

            LazyColumn(state = list, modifier = Modifier.fillMaxSize().then(sheet)) {
                if (compact) item(key = "contract") { header() }
                deals()

                item(key = "navigation") {
                    Spacer(Modifier.fillMaxWidth().height(bottomPadding).background(MaterialTheme.colorScheme.background))
                }
            }
        }
    }
}
