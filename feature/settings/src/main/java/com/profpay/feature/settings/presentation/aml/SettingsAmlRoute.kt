package com.profpay.feature.settings.presentation.aml

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.main.SettingsViewModel

@Composable
fun SettingsAmlRoute(
    viewModel: SettingsViewModel,
    availability: AutoAmlAvailability,
    frame: SettingsFrame,
    goToBack: () -> Unit,
) {
    val enabled by viewModel.autoAmlEnabled.collectAsStateWithLifecycle()
    val available = availability == AutoAmlAvailability.AVAILABLE

    AmlSettingsScreen(
        availability = availability,
        enabled = available && enabled,
        onEnabledChange = { if (available) viewModel.setAutoAmlEnabled(it) },
        onBack = goToBack,
        frame = frame,
    )
}
