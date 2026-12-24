package com.profpay.feature.auth.presentation.biometric

import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.profpay.feature.auth.R
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
internal fun rememberBiometricLogin(
    viewModel: PinLockViewModel,
    forPinChange: Boolean,
    onPinRequired: () -> Unit,
): (() -> Unit)? {
    val activity = LocalActivity.current as? FragmentActivity ?: return null

    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG
    val available = remember(activity) {
        BiometricManager.from(activity).canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }
    if (!available) return null

    val pinRequired = rememberUpdatedState(onPinRequired)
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
    var preparing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    DisposableEffect(activity, viewModel) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (prompt != null) viewModel.cancelBiometric()
            }

            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                if (prompt != null) viewModel.completeBiometric(result.cryptoObject?.cipher)
            }
        }
        val current = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
        prompt = current

        onDispose {
            prompt = null
            if (!activity.isChangingConfigurations) {
                viewModel.cancelBiometric()
                current.cancelAuthentication()
            }
        }
    }

    val authenticate: () -> Unit = {
        val current = prompt
        if (current != null && !preparing) {
            preparing = true
            scope.launch(Dispatchers.Main.immediate) {
                try {
                    val cipher = viewModel.prepareBiometric(forPinChange)
                    if (prompt !== current) return@launch

                    prompted = true
                    if (cipher == null) {
                        pinRequired.value()
                    } else {
                        current.authenticate(info, BiometricPrompt.CryptoObject(cipher))
                    }
                } finally {
                    preparing = false
                }
            }
        }
    }

    // При повороте AndroidX сохраняет окно. ViewModel сохраняет привязанную к нему операцию.
    LaunchedEffect(prompt) {
        if (prompt != null && !prompted) authenticate()
    }

    return authenticate
}
