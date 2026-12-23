package com.profpay.wallet.presentation.ui.screens.lockScreen

import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.config.repository.BiometricSettingsRepository
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import kotlinx.coroutines.Dispatchers
import org.mockito.Mockito

internal fun testPinLockViewModel(store: PinManager, lock: AppLockManager) = PinLockViewModel(
    pinManager = store,
    appLockManager = lock,
    io = Dispatchers.Main.immediate,
    biometrics = Mockito.mock(BiometricSettingsRepository::class.java),
    privacy = WalletPrivacy { false },
)
