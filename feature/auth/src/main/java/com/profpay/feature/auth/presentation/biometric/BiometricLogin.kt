package com.profpay.feature.auth.presentation.biometric

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.feature.auth.presentation.model.PinLockViewModel

@Composable
internal fun biometricLoginEnabled(viewModel: PinLockViewModel): Boolean {
    if (LocalActivity.current !is FragmentActivity || viewModel.isPrivate()) return false

    val settings by viewModel.biometricSettings.collectAsStateWithLifecycle()

    return settings.enabled
}
