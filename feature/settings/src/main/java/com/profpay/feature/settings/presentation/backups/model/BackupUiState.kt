package com.profpay.feature.settings.presentation.backups.model

import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo

data class BackupWallet(
    val address: String,
    val name: String,
    val addressCount: Int,
)

data class BackupUiState(
    val page: BackupPage = BackupPage.Home,
    val history: BackupHistory? = null,
    val items: List<BackupWallet> = emptyList(),
    val selected: Set<String> = emptySet(),
    val reserve: String? = null,
    val includeReserve: Boolean = false,
    val allSelected: Boolean = false,
    val drive: Boolean = false,
    val automatic: Boolean = false,
    val autoEnabled: Boolean = false,
    val paused: Boolean = false,
    val pendingSave: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val file: BackupInfo? = null,
    val waiting: Boolean = false,
) {
    val selectedAddressCount: Int
        get() = items.sumOf { if (it.address in selected) it.addressCount else 0 }
}
