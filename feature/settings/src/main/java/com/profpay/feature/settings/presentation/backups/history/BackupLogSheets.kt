package com.profpay.feature.settings.presentation.backups.history

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.core.ui.components.access.DeviceSheetIcon
import com.profpay.domain.user.model.BackupLogin
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupPrimaryAction
import com.profpay.feature.settings.presentation.security.devices.components.localTime
import com.profpay.feature.settings.presentation.security.devices.requests.LoginFact
import com.profpay.core.ui.R as UiR

internal sealed interface BackupLogSheet {
    data class Entry(
        val login: BackupLogin,
    ) : BackupLogSheet

    data object Protection : BackupLogSheet

    data object Unrecognized : BackupLogSheet
}

@Composable
internal fun BackupLogHelpSheet(onDismiss: () -> Unit, onMore: () -> Unit) {
    LogSheet(stringResource(R.string.backup_log_help), UiR.drawable.pp_ui_clock, onDismiss) {
        Explanation(
            stringResource(R.string.backup_log_help_summary),
        )
        Explanation(stringResource(R.string.backup_log_help_details))

        TextButton(
            onClick = onMore,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.backup_page_help)) }
    }
}

@Composable
internal fun BackupLogDetails(sheet: BackupLogSheet, onDismiss: () -> Unit, onUnrecognized: () -> Unit) {
    when (sheet) {
        is BackupLogSheet.Entry -> LogSheet(sheet.login.deviceName(), UiR.drawable.pp_ui_settings_phone, onDismiss) {
            LoginDetails(sheet.login)
            TextButton(
                onClick = onUnrecognized,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.backup_log_unrecognized)) }
        }

        BackupLogSheet.Protection -> LogSheet(stringResource(R.string.backup_protection), UiR.drawable.pp_ui_security_emergency, onDismiss) {
            Explanation(stringResource(R.string.backup_log_keep_separate))
            Explanation(stringResource(R.string.backup_log_avoid_sharing))
        }

        BackupLogSheet.Unrecognized -> LogSheet(stringResource(R.string.backup_log_unrecognized), UiR.drawable.pp_ui_security_emergency, onDismiss) {
            Explanation(
                stringResource(R.string.backup_log_revoke_hint),
            )
            Explanation(
                stringResource(R.string.backup_log_exposed_hint),
            )
        }
    }
}

@Composable
private fun LogSheet(
    title: String,
    @DrawableRes icon: Int,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    DeviceAccessSheet(
        title = title,
        titleAlign = TextAlign.Center,
        onDismiss = onDismiss,
        illustration = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DeviceSheetIcon(icon)
            }
        },
    ) {
        content()
        BackupPrimaryAction(stringResource(R.string.backup_understood), enabled = true, onClick = onDismiss)
    }
}

@Composable
private fun Explanation(message: String) {
    Text(
        message,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun LoginDetails(login: BackupLogin) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(17.dp))
            .padding(horizontal = 13.dp, vertical = 4.dp),
    ) {
        LoginFact(
            UiR.drawable.pp_ui_clock,
            stringResource(R.string.backup_log_timestamp),
            login.at.localTime(),
            compact = false,
        )
        HorizontalDivider(Modifier.padding(start = 27.dp))
        LoginFact(
            UiR.drawable.pp_ui_signin_globe,
            stringResource(R.string.backup_log_ip),
            login.ipAddress ?: stringResource(R.string.backup_log_missing),
            compact = false,
        )
        HorizontalDivider(Modifier.padding(start = 27.dp))
        LoginFact(
            UiR.drawable.pp_ui_settings_file,
            stringResource(R.string.backup_log_copy),
            login.id.take(8),
            compact = false,
        )
    }
}
