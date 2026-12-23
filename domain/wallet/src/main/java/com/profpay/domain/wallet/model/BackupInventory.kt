package com.profpay.domain.wallet.model

data class BackupItem(val address: String, val name: String, val addressCount: Int)

class BackupInventory(val wallets: List<BackupItem>, val reserve: String?)

data class BackupSaveStatus(val autoEnabled: Boolean, val paused: Boolean, val pending: Boolean)
