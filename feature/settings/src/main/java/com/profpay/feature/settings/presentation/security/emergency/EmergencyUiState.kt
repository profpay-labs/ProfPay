package com.profpay.feature.settings.presentation.security.emergency

enum class EmergencyStep {
    Overview,
    Authorize,
    Choose,
    Repeat,
    Reactivate,
    Seed,
    Reserve,
    Confirm,
    Arm,
    Disable,
    Disarm,
}

enum class EmergencyMode(
    val enabled: Boolean,
) {
    Unconfigured(false),
    Paused(false),
    NeedsWallet(true),
    Ready(true),
    Armed(true),
}

data class EmergencyUiState(
    val step: EmergencyStep = EmergencyStep.Overview,
    val mode: EmergencyMode? = null,
    val busy: Boolean = false,
    val message: String? = null,
)
