package com.profpay.wallet.notification

internal sealed interface NotificationTarget {
    data object Devices : NotificationTarget
    data object WalletHistory : NotificationTarget
    data class Contract(val dealId: Long? = null) : NotificationTarget
    data class SystemTrxTransfer(val transactionId: Long) : NotificationTarget
    data class Transfer(val transactionId: Long, val focusAml: Boolean = false) : NotificationTarget
}
