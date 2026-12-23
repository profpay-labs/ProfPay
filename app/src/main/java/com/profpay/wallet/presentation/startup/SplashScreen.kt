package com.profpay.wallet.presentation.startup

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.splash.SplashPrism
import com.profpay.wallet.presentation.ui.feature.splash.prismBackdrop
import com.profpay.wallet.presentation.ui.feature.splash.reveal
import com.profpay.wallet.presentation.ui.theme.applyWalletBars
import com.profpay.wallet.presentation.ui.theme.isGraphite

private const val AnimationMillis = 934

// Инициализация и стартовый маршрут показывают одну заставку без повторной сборки сот.
@Composable
internal fun rememberSplashScreen(): @Composable () -> Unit {
    val elapsed = remember { Animatable(0f) }

    return {
        LaunchedEffect(elapsed) {
            val remaining = AnimationMillis - elapsed.value.toInt()
            if (remaining > 0) {
                elapsed.animateTo(AnimationMillis.toFloat(), tween(remaining, easing = LinearEasing))
            }
        }

        SplashScreen { elapsed.value }
    }
}

@Composable
private fun SplashScreen(elapsed: () -> Float) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val activity = LocalActivity.current as? ComponentActivity

    LifecycleResumeEffect(activity, dark) {
        activity?.applyWalletBars(dark, immersive = true)
        onPauseOrDispose { activity?.applyWalletBars(dark) }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().prismBackdrop(dark),
        contentAlignment = Alignment.Center,
    ) {
        val width = minOf(this.maxWidth, this.maxHeight * 0.86f, 460.dp)
        val wordSize = with(LocalDensity.current) { (width * 0.124f).toSp() }

        Column(
            modifier = Modifier.offset(y = -this.maxHeight * 0.014f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(width * 0.041f),
        ) {
            SplashPrism(dark, elapsed, Modifier.width(width * 0.79f))

            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                fontSize = wordSize,
                lineHeight = wordSize * 1.18f,
                letterSpacing = (-0.052).em,
                maxLines = 1,
                modifier = Modifier.graphicsLayer {
                    val progress = reveal(elapsed(), start = 348, duration = 430)
                    alpha = progress
                    translationY = 12.dp.toPx() * (1f - progress)
                },
            )
        }
    }
}
