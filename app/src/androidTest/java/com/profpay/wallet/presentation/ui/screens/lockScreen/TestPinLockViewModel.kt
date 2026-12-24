package com.profpay.wallet.presentation.ui.screens.lockScreen

import com.profpay.core.security.biometric.BiometricLoginKey
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.config.repository.BiometricSettings
import com.profpay.domain.config.repository.BiometricSettingsRepository
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.mockito.Mockito

internal fun testPinLockViewModel(
    store: PinManager,
    lock: AppLockManager,
    biometricKey: BiometricLoginKey = BiometricLoginKey(),
    biometricEnabled: Boolean = false,
) = PinLockViewModel(
    pinManager = store,
    appLockManager = lock,
    io = if (biometricEnabled) Dispatchers.IO else Dispatchers.Main.immediate,
    biometrics = Mockito.mock(BiometricSettingsRepository::class.java).apply {
        Mockito.`when`(settings).thenReturn(MutableStateFlow(BiometricSettings(biometricEnabled, hidden = false)))
    },
    privacy = WalletPrivacy { false },
    biometricKey = biometricKey,
)
