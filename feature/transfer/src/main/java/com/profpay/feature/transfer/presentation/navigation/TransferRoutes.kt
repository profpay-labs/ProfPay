package com.profpay.feature.transfer.presentation.navigation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Сохраняем идентификаторы старых экранов в сохраненном стеке вкладки.
private const val LEGACY_ROUTE = "com.profpay.wallet.presentation.ui.navigation.Route."

@Serializable
@SerialName(LEGACY_ROUTE + "WalletSend")
data class WalletSend(
    val addressId: Long,
    val tokenName: String,
)

@Serializable
@SerialName(LEGACY_ROUTE + "TransactionDetails")
data class TransactionDetails(val transactionId: Long? = null, val focusAml: Boolean = false)
