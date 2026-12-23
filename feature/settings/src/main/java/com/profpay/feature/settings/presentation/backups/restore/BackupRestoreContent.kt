package com.profpay.feature.settings.presentation.backups.restore

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupGroup
import com.profpay.feature.settings.presentation.backups.components.BackupIntro
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.model.BackupScreenEvent
import com.profpay.core.ui.R as UiR

@Composable
internal fun BackupRestoreContent(onEvent: (BackupScreenEvent) -> Unit, onSeed: () -> Unit) {
    BackupIntro(stringResource(R.string.backup_restore_source), stringResource(R.string.backup_restore_password_hint))
    BackupGroup {
        BackupRow(
            UiR.drawable.pp_ui_settings_file,
            stringResource(R.string.backup_open_file),
            stringResource(R.string.backup_open_file_location),
        ) { onEvent(BackupScreenEvent.ChooseFile(drive = false)) }
        BackupRow(
            R.drawable.pp_drive,
            stringResource(R.string.backup_page_drive),
            stringResource(R.string.backup_open_drive),
        ) { onEvent(BackupScreenEvent.ChooseFile(drive = true)) }
    }
    BackupGroup(stringResource(R.string.backup_restore_other)) {
        BackupRow(
            UiR.drawable.pp_ui_key,
            stringResource(R.string.backup_restore_seed),
            stringResource(R.string.backup_restore_seed_hint),
            onClick = onSeed,
        )
    }
}
