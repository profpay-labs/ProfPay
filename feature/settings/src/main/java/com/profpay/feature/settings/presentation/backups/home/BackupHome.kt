package com.profpay.feature.settings.presentation.backups.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupBanner
import com.profpay.feature.settings.presentation.backups.components.BackupGroup
import com.profpay.feature.settings.presentation.backups.components.BackupLink
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.components.walletCount
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.security.devices.components.deviceTimeLabel
import com.profpay.core.ui.R as UiR

@Composable
fun BackupHome(
    state: BackupUiState,
    create: () -> Unit,
    show: (BackupPage) -> Unit,
    refresh: () -> Unit,
) {
    val last = state.history?.backups?.firstOrNull { !it.revoked }

    if (last == null) {
        val title = if (state.history == null) stringResource(R.string.backup_page_home) else stringResource(R.string.backup_home_make_title)
        BackupBanner(
            title,
            stringResource(R.string.backup_home_make_hint),
            stringResource(R.string.backup_home_password_protected),
        )
    } else {
        val reserve = if (last.reserve) stringResource(R.string.backup_reserve_suffix) else ""
        BackupBanner(
            stringResource(R.string.backup_home_ready),
            stringResource(R.string.backup_home_ready_hint, last.createdAt.deviceTimeLabel(), walletCount(last.count), reserve),
            stringResource(R.string.backup_home_encrypted),
        )
    }

    BackupAction(stringResource(R.string.backup_home_create), !state.busy, onClick = create)
    BackupGroup(stringResource(R.string.backup_home_storage)) {
        val text = when {
            state.paused -> stringResource(R.string.backup_home_auto_paused)
            state.autoEnabled -> stringResource(R.string.backup_home_auto_active)
            else -> stringResource(R.string.backup_home_auto_configure)
        }
        BackupRow(R.drawable.pp_drive, stringResource(R.string.backup_page_drive), text) { show(BackupPage.Drive) }
        BackupRow(
            UiR.drawable.pp_ui_history,
            stringResource(R.string.backup_page_history),
            stringResource(R.string.backup_home_history_hint),
        ) {
            show(BackupPage.History)
        }
    }

    BackupGroup(stringResource(R.string.backup_home_access)) {
        BackupRow(
            UiR.drawable.pp_ui_download,
            stringResource(R.string.backup_restore),
            stringResource(R.string.backup_home_restore_hint),
        ) {
            show(BackupPage.Restore)
        }
        BackupRow(
            UiR.drawable.pp_ui_shield,
            stringResource(R.string.backup_page_log),
            stringResource(R.string.backup_home_log_hint),
        ) {
            show(BackupPage.Log)
        }
    }

    if (state.error != null) {
        BackupLink(stringResource(R.string.backup_home_retry), refresh)
    } else if (state.pendingSave) {
        BackupLink(stringResource(R.string.backup_home_refresh), refresh)
    }
}
