package com.profpay.wallet.presentation.ui.feature.biometricAuth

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
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.profpay.wallet.presentation.ui.screens.settings.BIOMETRIC_LOGIN
import com.profpay.wallet.presentation.ui.screens.settings.booleanSetting
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.security.EmergencyPrivacy

@Composable
internal fun rememberBiometricLogin(onAuthenticated: () -> Unit): (() -> Unit)? {
    val activity = LocalActivity.current as? FragmentActivity ?: return null
    if (EmergencyPrivacy.active(activity)) return null
    if (!sharedPref().booleanSetting(BIOMETRIC_LOGIN, true)) return null

    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
    val available = remember(activity) {
        BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }
    if (!available) return null

    val success = rememberUpdatedState(onAuthenticated)
    val info = remember {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Вход в ProfPay")
            .setNegativeButtonText("Ввести PIN-код")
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
