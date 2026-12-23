package com.profpay.feature.settings.presentation.backups.restore

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupGroup
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.model.BackupScreenEvent
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.core.ui.R as UiR

@Composable
internal fun BackupReview(state: BackupUiState, onEvent: (BackupScreenEvent) -> Unit) {
    BackupGroup(stringResource(R.string.backup_restore_which)) {
        state.items.forEach { item ->
            val hint = item.address.take(6) + "…" + item.address.takeLast(4)
            BackupRow(
                UiR.drawable.pp_ui_wallet, item.name, stringResource(R.string.backup_restore_address_count, hint, item.addressCount),
                selected = item.address in state.selected,
            ) { onEvent(BackupScreenEvent.SelectWallet(item.address)) }
        }
        state.reserve?.let { address ->
            BackupRow(
                UiR.drawable.pp_ui_vault,
                stringResource(R.string.backup_reserve),
                stringResource(R.string.backup_reserve_key),
                state.includeReserve,
            ) {
                onEvent(BackupScreenEvent.SelectWallet(address))
            }
        }
    }

    DeviceNote(stringResource(R.string.backup_restore_merge))
    if (state.waiting) {
        DeviceNote(stringResource(R.string.backup_restore_approve_merge), warning = true)
    }

    val button = if (state.waiting) stringResource(R.string.backup_restore_check_approval) else stringResource(R.string.backup_restore)
    BackupAction(button, !state.busy && state.selected.isNotEmpty(), onClick = { onEvent(BackupScreenEvent.Restore) })
}
