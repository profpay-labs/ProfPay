package com.profpay.feature.onboarding.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

class OnboardingConnection(
    val issue: String? = null,
    val profileDetails: (() -> Unit)? = null,
    val capsule: @Composable (Modifier, Boolean) -> Unit = { _, _ -> },
    val warning: @Composable (Boolean, String, () -> Unit, Modifier) -> Unit = { _, _, _, _ -> },
    val notices: @Composable () -> Unit = {},
    val showIssue: (String) -> Unit = {},
    val whenOnline: (() -> Unit) -> Unit = { it() },
)

val LocalOnboardingConnection = compositionLocalOf { OnboardingConnection() }
