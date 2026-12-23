package com.profpay.feature.settings.presentation.backups.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupGroup
import com.profpay.feature.settings.presentation.backups.components.BackupLink
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupScreenEvent
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.security.devices.components.deviceTimeLabel
import com.profpay.core.ui.R as UiR

@Composable
internal fun BackupVersions(state: BackupUiState, onEvent: (BackupScreenEvent) -> Unit) {
    val files = state.history?.backups.orEmpty()

    if (files.isEmpty()) {
        val message = if (state.history == null) R.string.backup_history_unavailable else R.string.backup_history_empty
        DeviceNote(stringResource(message))
    } else {
        BackupGroup(stringResource(R.string.backup_history_versions)) {
            files.forEach { file ->
                val storage = if (file.storage == "DRIVE") R.drawable.pp_drive else UiR.drawable.pp_ui_settings_file
                val status = if (file.revoked) R.string.backup_history_revoked else R.string.backup_history_verify_file
                val detail = stringResource(R.string.backup_history_file_status, stringResource(status), file.id.take(8))

                BackupRow(
                    storage,
                    file.createdAt.deviceTimeLabel(),
                    detail,
                ) {
                    onEvent(BackupScreenEvent.ChooseFile(drive = false, file = file))
                }
            }
        }
    }

    BackupGroup(stringResource(R.string.backup_history_manage)) {
        BackupRow(
            UiR.drawable.pp_ui_settings_lock,
            stringResource(R.string.backup_history_change_password),
            stringResource(R.string.backup_history_change_password_hint),
        ) {
            onEvent(BackupScreenEvent.Create())
        }
        BackupRow(
            UiR.drawable.pp_ui_shield,
            stringResource(R.string.backup_page_log),
            stringResource(R.string.backup_history_check_devices),
        ) { onEvent(BackupScreenEvent.Show(BackupPage.Log)) }
        files.filterNot { it.revoked }.forEach { file ->
            BackupRow(
                UiR.drawable.pp_ui_delete,
                stringResource(R.string.backup_page_revoke),
                stringResource(R.string.backup_history_file_date, file.createdAt.deviceTimeLabel(), file.id.take(8)),
            ) {
                onEvent(BackupScreenEvent.Show(BackupPage.Revoke, file))
            }
        }
    }

    DeviceNote(stringResource(R.string.backup_history_password_notice))
    BackupLink(stringResource(R.string.backup_history_refresh), { onEvent(BackupScreenEvent.Refresh) })
}
