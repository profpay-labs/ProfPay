package com.profpay.feature.settings.presentation.backups.model

fun BackupState.toUiState(): BackupUiState = BackupUiState(
    page = page,
    history = history,
    items = items.map { BackupWallet(it.address, it.name, it.addressCount) },
    selected = selected,
    reserve = reserve,
    includeReserve = includeReserve,
    allSelected = allSelected,
    drive = drive,
    automatic = automatic,
    autoEnabled = autoEnabled,
    paused = paused,
    pendingSave = pendingSave,
    busy = busy,
    error = error,
    file = file,
    waiting = waiting,
)
