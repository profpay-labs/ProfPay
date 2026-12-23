package com.profpay.feature.settings.presentation.main

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.feature.settings.presentation.account.SettingsAccountViewModel
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.WithSettingsMessages
import com.profpay.feature.settings.presentation.model.SettingsTheme

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    frame: SettingsFrame,
    appNotifications: Boolean,
    privateMode: Boolean,
    biometric: Boolean,
    goToSettingsNotifications: () -> Unit,
    goToSettingsAccount: () -> Unit,
    goToSettingsSecurity: () -> Unit,
    goToSettingsAml: () -> Unit,
    themeViewModel: ThemeViewModel = hiltViewModel(),
    account: SettingsAccountViewModel = hiltViewModel(),
) {
    val theme by themeViewModel.themeValue.collectAsStateWithLifecycle()
    val profile by account.state.collectAsStateWithLifecycle()
    val telegram by viewModel.telegramEnabled.collectAsStateWithLifecycle()
    val autoAml by viewModel.autoAmlEnabled.collectAsStateWithLifecycle()

    WithSettingsMessages(viewModel) {
        SettingsScreen(
            currentTheme = SettingsTheme.fromStoredValue(theme),
            onThemeSelected = themeViewModel::setTheme,
            onAccount = goToSettingsAccount,
            onAml = goToSettingsAml,
            onNotifications = goToSettingsNotifications,
            onSecurity = goToSettingsSecurity,
            profileState = profile,
            appNotifications = appNotifications,
            telegramNotifications = telegram,
            autoAml = !privateMode && autoAml,
            biometric = !privateMode && biometric,
            frame = frame,
        )
    }
}
