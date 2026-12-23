package com.profpay.feature.settings.presentation.backups.model

import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.wallet.model.BackupItem

data class BackupMergePrompt(val address: String, val offer: ProfileMergeOffer)

data class BackupState(
    val page: BackupPage = BackupPage.Home,
    val history: BackupHistory? = null,
    val items: List<BackupItem> = emptyList(),
    val selected: Set<String> = emptySet(),
    val reserve: String? = null,
    val includeReserve: Boolean = false,
    val drive: Boolean = false,
    val automatic: Boolean = false,
    val autoEnabled: Boolean = false,
    val paused: Boolean = false,
    val pendingSave: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val file: BackupInfo? = null,
    val merge: BackupMergePrompt? = null,
    val waiting: Boolean = false,
) {
    val allSelected: Boolean
        get() = items.isNotEmpty() && items.all { it.address in selected } && (reserve == null || includeReserve)

    fun selectAll(include: Boolean): BackupState = copy(
        selected = if (include) items.map { it.address }.toSet() else emptySet(),
        includeReserve = include && reserve != null,
    )

    fun toggle(address: String): BackupState {
        if (address == reserve) return copy(includeReserve = !includeReserve)

        val wallets = if (address in selected) selected - address else selected + address

        return copy(selected = wallets)
    }
}
