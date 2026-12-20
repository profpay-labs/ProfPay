package com.profpay.wallet.presentation.ui.widgets

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun SeedStepLayout(
    step: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable (compact: Boolean) -> Unit,
    content: @Composable ColumnScope.(compact: Boolean, availableHeight: Dp) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val viewport = maxHeight
        val availableHeight = viewport - getBottomPadding().dp
        val compact = availableHeight < 780.dp
        val scroll = rememberScrollState()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .heightIn(min = viewport)
                .walletNavigationPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.fillMaxWidth().prismBackdrop(colors.isGraphite).statusBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SeedTopBar(step, compact, onBack)
                SuccessCapsuleSpace()
                header(compact)

                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(if (compact) 20.dp else 26.dp)
                        .background(colors.background, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)),
                )
            }

            content(compact, availableHeight)
        }

        SeedStatusBar(scroll)
    }
}

@Composable
internal fun SeedStatusBar(scroll: ScrollState) {
    if (!scroll.canScrollBackward) return

    val dark = MaterialTheme.colorScheme.isGraphite
    Spacer(
        Modifier.fillMaxWidth()
            .graphicsLayer { alpha = (scroll.value / size.height.coerceAtLeast(1f)).coerceAtMost(1f) }
            .background(if (dark) Color(0xFF0D1519) else Color(0xFF123485))
            .statusBarsPadding(),
    )
}

@Composable
internal fun SeedTopBar(
    step: Int,
    compact: Boolean,
    onBack: () -> Unit,
    backEnabled: Boolean = true,
    title: @Composable () -> Unit = {
        Text(
            text = "Новый кошелёк",
            style = MaterialTheme.typography.titleSmall,
            fontSize = if (compact) 16.sp else 18.sp,
            color = Color.White,
        )
    },
) {
    Row(
        Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(start = 4.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, enabled = backEnabled) {
            val tint = Color.White.copy(alpha = if (backEnabled) 1f else 0.45f)
            Icon(painterResource(R.drawable.pp_back), "Назад", tint = tint)
        }

        Box(Modifier.weight(1f).padding(end = 8.dp)) { title() }

        ConnectionCapsule(Modifier.padding(end = 6.dp), compact = true)

        Row(
            Modifier.background(Color.White.copy(alpha = 0.14f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "$step из 2",
                Modifier.padding(end = 3.dp),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
            )
            if (LocalConnection.current.issue == null) repeat(2) { index ->
                val color = if (index < step) Color.White else Color.White.copy(alpha = 0.36f)
                Spacer(Modifier.size(15.dp, 4.dp).background(color, CircleShape))
            }
        }
    }
}
