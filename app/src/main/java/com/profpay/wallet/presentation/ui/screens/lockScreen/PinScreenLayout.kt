package com.profpay.wallet.presentation.ui.screens.lockScreen

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.lockScreen.NumberBoard
import com.profpay.wallet.presentation.ui.feature.lockScreen.PinHive
import com.profpay.wallet.presentation.ui.feature.lockScreen.PinProgress
import com.profpay.wallet.presentation.ui.feature.lockScreen.pinBackdrop
import com.profpay.wallet.presentation.ui.feature.settings.SettingsBackBar
import com.profpay.wallet.presentation.ui.theme.applyWalletBars
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun PinScreenLayout(
    prompt: String,
    enteredDigits: Int,
    snackbarHostState: SnackbarHostState,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean = enteredDigits > 0,
    onBiometric: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    isError: Boolean = false,
    onErrorReset: () -> Unit = {},
    hint: String? = null,
) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val activity = LocalActivity.current as? ComponentActivity

    LifecycleResumeEffect(activity, dark) {
        activity?.applyWalletBars(dark, immersive = true)
        onPauseOrDispose { activity?.applyWalletBars(dark) }
    }

    Scaffold(
        modifier = Modifier.pinBackdrop(dark),
        containerColor = Color.Transparent,
        snackbarHost = {
            snackbarHostState.currentSnackbarData?.let { error ->
                key(error) {
                    PrismError(
                        title = "Ошибка PIN-кода",
                        message = error.visuals.message,
                        actionLabel = "Понятно",
                        onAction = error::dismiss,
                        onDismiss = error::dismiss,
                    )
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val landscape = maxWidth > maxHeight && maxWidth >= 480.dp
            val width = minOf(if (landscape) maxWidth / 2 else maxWidth, 460.dp)
            val height = maxOf(maxHeight, if (landscape) 240.dp else 424.dp)
            val bottom = (height * 0.046f).coerceIn(12.dp, 34.dp)
            val keypadHeight = if (landscape) {
                minOf(height - bottom * 2, 396.dp)
            } else {
                (height * 0.503f).coerceIn(216.dp, 396.dp)
            }
            val headerHeight = if (landscape) minOf(height, 396.dp) else height - keypadHeight - bottom

            // В узком окне оставляем доступ ко всему блоку, включая нижний ряд клавиш.
            Box(
                modifier = Modifier.align(Alignment.Center)
                    .width(if (landscape) width * 2 else width)
                    .verticalScroll(rememberScrollState())
                    .height(height),
            ) {
                PinHeader(
                    prompt = prompt,
                    enteredDigits = enteredDigits,
                    hint = hint,
                    onBack = onBack,
                    isError = isError,
                    onErrorReset = onErrorReset,
                    modifier = Modifier
                        .align(if (landscape) Alignment.CenterStart else Alignment.TopCenter)
                        .size(width, headerHeight),
                )

                NumberBoard(
                    onDigit = onDigit,
                    canDelete = canDelete,
                    onDelete = onDelete,
                    onBiometric = onBiometric,
                    modifier = Modifier
                        .align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter)
                        .padding(bottom = if (landscape) 0.dp else bottom)
                        .size(width, keypadHeight)
                        .padding(horizontal = width * if (width <= 340.dp) 0.04f else 0.068f),
                )
            }
        }
    }
}

@Composable
private fun PinHeader(
    prompt: String,
    enteredDigits: Int,
    hint: String?,
    onBack: (() -> Unit)?,
    isError: Boolean,
    onErrorReset: () -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier) {
        val width = maxWidth
        val margin = maxWidth * if (maxWidth <= 340.dp) 0.06f else 0.077f
        val compact = maxHeight < 255.dp
        val hiveSize = minOf(maxWidth * 0.482f, maxHeight * 0.69f)
        val titleHeight = minOf(maxWidth * 0.22f, maxHeight * 0.32f, 86.dp)

        val progressGap = if (compact) 15.dp else 24.dp
        // Подсказка при создании не смещает индикаторы между первым вводом и повтором.
        val titleTop = (maxHeight - titleHeight - progressGap - 6.dp) / 2 + if (compact) 22.dp else 12.dp

        if (onBack == null) {
            Row(
                modifier = Modifier.padding(start = margin, top = (maxHeight * 0.16f - 14.dp).coerceIn(4.dp, 40.dp)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(painterResource(R.drawable.pp_vault), null, Modifier.size(28.dp), tint = Color.White)
                Text(
                    text = "ProfPay",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    letterSpacing = (-0.95).sp,
                )
            }
        } else {
            SettingsBackBar("Смена PIN-кода", onBack)
        }

        PinHive(
            size = hiveSize,
            complete = enteredDigits == 4,
            modifier = Modifier.align(Alignment.CenterEnd)
                .offset(x = -maxWidth * 0.015f, y = if (compact) 18.dp else 6.dp),
        )

        if (onBack == null && LocalConnection.current.issue == ConnectionIssue.Internet) {
            ConnectionCapsule(Modifier.align(Alignment.TopEnd).padding(end = 12.dp), compact = true)
        }

        Column(
            modifier = Modifier.offset(x = margin, y = titleTop),
        ) {
            BasicText(
                text = prompt,
                modifier = Modifier.width(width * 0.41f).height(titleHeight).wrapContentHeight(),
                style = MaterialTheme.typography.displayMedium.copy(
                    color = Color.White,
                    letterSpacing = (-0.04).em,
                    lineHeight = 1.1.em,
                    fontFeatureSettings = "pnum",
                ),
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 37.sp),
                maxLines = 2,
            )

            Spacer(Modifier.height(progressGap))
            PinProgress(
                enteredDigits = enteredDigits,
                barWidth = minOf(width * 0.066f, 27.dp),
                isError = isError,
                onErrorReset = onErrorReset,
            )

            if (hint != null) {
                BasicText(
                    text = hint,
                    modifier = Modifier.padding(top = 10.dp).width(width * 0.4f),
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.White.copy(alpha = 0.85f)),
                    autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp),
                    maxLines = 1,
                )
            }
        }
    }
}
