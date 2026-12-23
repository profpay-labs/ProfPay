package com.profpay.wallet.presentation.navigation

import androidx.compose.runtime.Composable
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.feature.auth.presentation.components.PinScreenFrame
import com.profpay.wallet.presentation.connection.LocalConnection

@Composable
internal fun pinScreenFrame(): PinScreenFrame {
    val issue = LocalConnection.current.issue

    return PinScreenFrame(
        hasConnectionIssue = issue != null,
        showOfflineIndicator = issue == ConnectionIssue.Internet,
        connectionIndicator = { ConnectionCapsule(it, compact = true) },
    )
}
