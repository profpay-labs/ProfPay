package com.profpay.feature.onboarding.presentation.components

import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.profpay.feature.onboarding.R

@Composable
fun SecureSeedWindow() {
    val window = LocalActivity.current?.window ?: return

    DisposableEffect(window) {
        // При переходе между шагами оба экрана некоторое время находятся в композиции.
        val decor = window.decorView
        val owners = decor.getTag(R.id.seed_window_owners) as? Int ?: 0
        val manageFlag = owners > 0 || window.attributes.flags and FLAG_SECURE == 0
        if (manageFlag) {
            if (owners == 0) window.addFlags(FLAG_SECURE)
            decor.setTag(R.id.seed_window_owners, owners + 1)
        }

        onDispose {
            if (manageFlag) {
                val remaining = (decor.getTag(R.id.seed_window_owners) as Int) - 1
                decor.setTag(R.id.seed_window_owners, remaining.takeIf { it > 0 })
                if (remaining == 0) window.clearFlags(FLAG_SECURE)
            }
        }
    }
}
