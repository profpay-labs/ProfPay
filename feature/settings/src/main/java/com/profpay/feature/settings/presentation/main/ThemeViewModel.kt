package com.profpay.feature.settings.presentation.main

import androidx.lifecycle.ViewModel
import com.profpay.domain.config.repository.ThemeRepository
import com.profpay.feature.settings.presentation.model.SettingsTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
) : ViewModel() {

    val themeValue = themeRepository.themeValue

    fun setTheme(theme: SettingsTheme) {
        themeRepository.setTheme(theme.storedValue)
    }
}
