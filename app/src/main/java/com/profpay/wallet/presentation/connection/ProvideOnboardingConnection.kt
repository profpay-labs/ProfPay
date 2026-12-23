package com.profpay.wallet.presentation.connection

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.connection.ConnectionSignal
import com.profpay.feature.onboarding.presentation.components.LocalOnboardingConnection
import com.profpay.feature.onboarding.presentation.components.OnboardingConnection
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace

@Composable
internal fun ProvideOnboardingConnection(content: @Composable () -> Unit) {
    val connection = LocalConnection.current
    val onboardingConnection = remember(connection) {
        OnboardingConnection(
            issue = connection.issue?.name,
            profileDetails = connection.details.takeIf { connection.profile != null },
            capsule = { modifier, compact -> ConnectionCapsule(modifier, compact) },
            warning = { visible, reason, dismiss, modifier ->
                ConnectionSignal(
                    status = connection.issue?.status?.takeIf { visible },
                    reason = reason,
                    onDismiss = dismiss,
                    onRetry = connection.retry,
                    modifier = modifier,
                )
            },
            notices = { SuccessCapsuleSpace() },
            showIssue = connection.showIssue,
            whenOnline = connection::whenOnline,
        )
    }

    CompositionLocalProvider(LocalOnboardingConnection provides onboardingConnection, content = content)
}
