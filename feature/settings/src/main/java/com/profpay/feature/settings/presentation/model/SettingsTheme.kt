package com.profpay.feature.settings.presentation.model

import androidx.annotation.StringRes
import com.profpay.domain.config.repository.ThemeRepository
import com.profpay.feature.settings.R

enum class SettingsTheme(@StringRes internal val label: Int, internal val storedValue: Int) {
    LIGHT(R.string.settings_theme_light, ThemeRepository.LIGHT),
    DARK(R.string.settings_theme_dark, ThemeRepository.DARK),
    SYSTEM(R.string.settings_theme_system, ThemeRepository.SYSTEM),
    ;

    companion object {
        fun fromStoredValue(value: Int): SettingsTheme? = entries.firstOrNull { it.storedValue == value }
    }
}
