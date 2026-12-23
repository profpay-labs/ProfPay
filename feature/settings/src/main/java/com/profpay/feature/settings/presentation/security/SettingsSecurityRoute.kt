package com.profpay.feature.settings.presentation.security

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.WalletSpace
import com.profpay.feature.settings.presentation.components.SettingsFrame

@Composable
fun SettingsSecurityRoute(
    frame: SettingsFrame,
    privateMode: Boolean,
    goToBack: () -> Unit,
    goToLock: () -> Unit,
    goToEmergency: (() -> Unit)? = null,
    goToDevices: (() -> Unit)? = null,
    goToBackups: (() -> Unit)? = null,
    viewModel: BiometricSettingsViewModel = hiltViewModel(),
) {
    val biometrics by viewModel.state.collectAsStateWithLifecycle()
    val biometry = biometrics.enabled.takeIf { !privateMode && !biometrics.hidden }
    val primary = WalletSpace.current == WalletSpace.Primary

    SecurityScreen(
        frame = frame,
        biometry = biometry,
        onBiometryChange = viewModel::setEnabled,
        goToBack = goToBack,
        goToLock = goToLock,
        goToEmergency = goToEmergency.takeIf { primary },
        goToDevices = goToDevices,
        goToBackups = goToBackups.takeIf { primary },
    )
}
