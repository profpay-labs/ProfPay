package com.profpay.feature.settings.presentation.backups.history

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupIntro
import com.profpay.feature.settings.presentation.backups.components.BackupLink
import com.profpay.feature.settings.presentation.backups.model.BackupUiState

@Composable
internal fun RevokeBackup(
    state: BackupUiState,
    onRevoke: () -> Unit,
    onBack: () -> Unit,
) {
    BackupIntro(
        stringResource(R.string.backup_revoke_title),
        stringResource(R.string.backup_revoke_file_hint, state.file?.id?.take(8).toString()),
    )
    DeviceNote(
        stringResource(R.string.backup_revoke_warning),
        true,
    )
    BackupAction(stringResource(R.string.backup_page_revoke), !state.busy, danger = true, onClick = onRevoke)
    BackupLink(stringResource(R.string.backup_cancel), onBack)
}
