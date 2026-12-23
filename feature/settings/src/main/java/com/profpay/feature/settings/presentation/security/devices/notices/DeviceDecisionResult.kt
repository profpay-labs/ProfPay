package com.profpay.feature.settings.presentation.security.devices.notices

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.core.ui.components.access.DeviceAction
import com.profpay.core.ui.components.access.DeviceSheetIcon
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.security.devices.components.SheetText
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.core.ui.R as UiR

@Composable
fun DecisionResult(feedback: DeviceFeedback, onDismiss: () -> Unit) {
    when (feedback) {
        DeviceFeedback.LoginAllowed -> AccessResult(
            stringResource(R.string.security_login_allowed),
            stringResource(R.string.security_login_allowed_description),
            onDismiss = onDismiss,
        )

        DeviceFeedback.LoginDenied -> AccessResult(
            stringResource(R.string.security_request_denied),
            stringResource(R.string.security_login_denied_description),
            onDismiss = onDismiss,
        )

        DeviceFeedback.MergeAllowed -> AccessResult(
            stringResource(R.string.security_merge_allowed),
            stringResource(R.string.security_merge_allowed_description),
            onDismiss = onDismiss,
        )

        DeviceFeedback.MergeDenied -> AccessResult(
            stringResource(R.string.security_import_cancelled),
            stringResource(R.string.security_import_cancelled_description),
            onDismiss = onDismiss,
        )

        DeviceFeedback.LoginRecognized -> AccessResult(
            stringResource(R.string.security_login_recognized),
            stringResource(R.string.security_login_recognized_description),
            onDismiss = onDismiss,
        )

        DeviceFeedback.DecisionUnconfirmed -> AccessResult(
            stringResource(R.string.security_decision_unconfirmed),
            stringResource(R.string.security_decision_unconfirmed_description),
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoverySaved -> AccessResult(
            stringResource(R.string.security_profile_file_saved),
            stringResource(R.string.security_profile_file_saved_description),
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryUnconfirmed -> AccessResult(
            stringResource(R.string.security_profile_registration_unconfirmed),
            stringResource(R.string.security_profile_registration_unconfirmed_description),
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryWriteFailed -> AccessResult(
            stringResource(R.string.security_profile_file_write_failed),
            stringResource(R.string.security_profile_file_write_failed_description),
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryFirstDeviceRequired -> AccessResult(
            stringResource(R.string.security_profile_protection),
            stringResource(R.string.security_profile_first_device),
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryTrustedDeviceRequired -> AccessResult(
            stringResource(R.string.security_profile_protection),
            stringResource(R.string.security_profile_trusted_device),
            failed = true,
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun AccessResult(title: String, message: String, failed: Boolean = false, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    DeviceAccessSheet(
        title = title,
        onDismiss = onDismiss,
        illustration = {
            if (failed) {
                DeviceSheetIcon(UiR.drawable.pp_ui_security_emergency, colors.error)
            } else {
                DeviceSheetIcon(UiR.drawable.pp_ui_check, colors.greenColor)
            }
        },
    ) {
        SheetText(message)
        DeviceAction(
            label = stringResource(if (failed) R.string.security_understood else R.string.security_done),
            onClick = onDismiss,
        )
    }
}
