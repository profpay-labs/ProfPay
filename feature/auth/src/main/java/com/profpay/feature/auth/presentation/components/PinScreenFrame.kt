package com.profpay.feature.auth.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class PinScreenFrame(
    val hasConnectionIssue: Boolean = false,
    val showOfflineIndicator: Boolean = false,
    val connectionIndicator: @Composable (Modifier) -> Unit = {},
)
