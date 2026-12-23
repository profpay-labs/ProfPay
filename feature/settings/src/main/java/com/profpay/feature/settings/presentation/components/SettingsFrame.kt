package com.profpay.feature.settings.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

class SettingsFrame(
    val bottomPadding: Dp = 0.dp,
    val hasConnectionIssue: Boolean = false,
    val connectionIndicator: @Composable (Modifier, Boolean) -> Unit = { _, _ -> },
    val notice: @Composable () -> Unit = {},
)
