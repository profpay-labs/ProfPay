package com.profpay.feature.auth.presentation.biometric

import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.profpay.feature.auth.R

@Composable
internal fun rememberBiometricLogin(onAuthenticated: () -> Unit): (() -> Unit)? {
    val activity = LocalActivity.current as? FragmentActivity ?: return null

    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
    val available = remember(activity) {
        BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }
    if (!available) return null

    val success = rememberUpdatedState(onAuthenticated)
    val title = stringResource(R.string.biometric_title)
    val fallback = stringResource(R.string.biometric_use_pin)
    val info = remember(title, fallback) {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setNegativeButtonText(fallback)
            .setAllowedAuthenticators(authenticators)
            .build()
    }

    var prompted by rememberSaveable { mutableStateOf(false) }
    var prompt by remember { mutableStateOf<BiometricPrompt?>(null) }

    DisposableEffect(activity) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (prompt != null) success.value()
            }
        }
        val current = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        prompt = current

        // При повороте AndroidX восстанавливает окно, нужно лишь заново привязать callback.
        if (!prompted) {
            prompted = true
            current.authenticate(info)
        }

        onDispose {
            prompt = null
            if (!activity.isChangingConfigurations) current.cancelAuthentication()
        }
    }

    return { prompt?.authenticate(info) }
}
