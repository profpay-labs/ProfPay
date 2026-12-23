package com.profpay.wallet.presentation.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.feature.auth.presentation.components.PinScreenLayout
import com.profpay.feature.onboarding.presentation.components.SecureSeedWindow
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.onboarding.presentation.recovery.ProfileMergeSheet
import com.profpay.feature.onboarding.presentation.recovery.input.RecoveryVerificationScreen
import com.profpay.feature.settings.presentation.backups.WalletBackupRoute
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.security.emergency.EmergencyRoute
import com.profpay.wallet.presentation.connection.LocalConnection
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding

@Composable
internal fun settingsFrame(): SettingsFrame =
    SettingsFrame(
        bottomPadding = getBottomPadding().dp,
        hasConnectionIssue = LocalConnection.current.issue != null,
        connectionIndicator = { modifier, compact -> ConnectionCapsule(modifier, compact) },
        notice = { SuccessCapsuleSpace() },
    )

@Composable
internal fun WalletBackupDestination(
    restoreOnly: Boolean,
    onBack: () -> Unit,
    onSeed: () -> Unit,
    onRestored: () -> Unit,
) {
    WalletBackupRoute(
        restoreOnly = restoreOnly,
        onBack = onBack,
        onSeed = onSeed,
        onRestored = onRestored,
        frame = settingsFrame(),
        mergeSheet = { prompt, confirm, cancel ->
            ProfileMergeSheet(
                state = WalletCreationState.MergeRequired(prompt.address, prompt.offer),
                onConfirm = confirm,
                onCancel = cancel,
            )
        },
    )
}

@Composable
internal fun EmergencyDestination(onBack: () -> Unit) {
    SecureSeedWindow()

    EmergencyRoute(
        frame = { settingsFrame() },
        goToBack = onBack,
        pinEntry = { prompt, enteredDigits, hint, onDigit, onDelete, onBack ->
            PinScreenLayout(
                frame = pinScreenFrame(),
                prompt = prompt,
                enteredDigits = enteredDigits,
                snackbarHostState = remember { SnackbarHostState() },
                onDigit = onDigit,
                onDelete = onDelete,
                onBack = onBack,
                hint = hint,
            )
        },
        seedVerification = { address, checking, error, onSubmit, onBack ->
            RecoveryVerificationScreen(
                address = address,
                checking = checking,
                error = error,
                onSubmit = onSubmit,
                onBack = onBack,
            )
        },
    )
}
