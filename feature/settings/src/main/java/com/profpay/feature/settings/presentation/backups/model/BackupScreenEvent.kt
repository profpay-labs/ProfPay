package com.profpay.feature.settings.presentation.backups.model

import com.profpay.domain.user.model.BackupInfo

sealed interface BackupScreenEvent {
    data class Create(val drive: Boolean = false, val automatic: Boolean = false) : BackupScreenEvent
    data class Show(val page: BackupPage, val file: BackupInfo? = null) : BackupScreenEvent
    data class ChooseFile(val drive: Boolean, val file: BackupInfo? = null) : BackupScreenEvent
    data class SelectWallet(val address: String) : BackupScreenEvent
    data object ToggleAll : BackupScreenEvent
    data class SelectDestination(val drive: Boolean) : BackupScreenEvent
    data object Refresh : BackupScreenEvent
    data object Restore : BackupScreenEvent
    data object DisableAutoBackup : BackupScreenEvent
    data object Revoke : BackupScreenEvent
}
