package com.profpay.feature.settings.presentation.security

import androidx.lifecycle.ViewModel
import com.profpay.domain.config.repository.BiometricSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class BiometricSettingsViewModel @Inject constructor(
    private val repository: BiometricSettingsRepository,
) : ViewModel() {
    val state = repository.settings

    fun setEnabled(enabled: Boolean) = repository.setEnabled(enabled)
}
