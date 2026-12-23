package com.profpay.core.ui.components.connection

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

data class ConnectionStatus(
    val label: String,
    val title: String,
    val message: String,
    @param:DrawableRes val icon: Int,
)

class ConnectionIndicator(
    val status: ConnectionStatus,
    val onRetry: () -> Unit,
    val openDetails: () -> Unit,
    val openProfile: (() -> Unit)? = null,
    val profileIcon: (@Composable (Color, Modifier, String?) -> Unit)? = null,
)

val LocalConnectionIndicator = compositionLocalOf<ConnectionIndicator?> { null }
