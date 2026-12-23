package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.profpay.core.common.di.WalletPreferencesModule
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.data.config.repository.BiometricSettingsRepositoryImpl
import com.profpay.feature.settings.presentation.security.BiometricSettingsViewModel
import com.profpay.feature.settings.presentation.security.SettingsSecurityRoute
import com.profpay.wallet.presentation.navigation.settingsFrame

@Composable
internal fun TestSettingsSecurityRoute(
    goToBack: () -> Unit,
    goToLock: () -> Unit,
    goToEmergency: (() -> Unit)? = null,
    goToDevices: (() -> Unit)? = null,
    goToBackups: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val preferences = WalletPreferencesModule.provideSharedPreferences(context)
    val viewModel = remember(preferences) {
        BiometricSettingsViewModel(BiometricSettingsRepositoryImpl(preferences))
    }

    SettingsSecurityRoute(
        frame = settingsFrame(),
        privateMode = EmergencyPrivacy.active(context),
        goToBack = goToBack,
        goToLock = goToLock,
        goToEmergency = goToEmergency,
        goToDevices = goToDevices,
        goToBackups = goToBackups,
        viewModel = viewModel,
    )
}
