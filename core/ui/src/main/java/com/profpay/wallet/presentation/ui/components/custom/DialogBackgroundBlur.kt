package com.profpay.wallet.presentation.ui.components.custom

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

@Composable
fun DialogBackgroundBlur() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val radius = with(LocalDensity.current) { 12.dp.roundToPx() }

    LaunchedEffect(window, radius) {
        window.attributes = window.attributes.apply {
            flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            blurBehindRadius = radius
        }
    }
}
