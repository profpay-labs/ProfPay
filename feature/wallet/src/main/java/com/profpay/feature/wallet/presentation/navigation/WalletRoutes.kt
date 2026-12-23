package com.profpay.feature.wallet.presentation.navigation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Сохраняем идентификаторы старых экранов в сохраненном стеке вкладки.
private const val LEGACY_ROUTE = "com.profpay.wallet.presentation.ui.navigation.Route."

// Маршруты старых стеков, в которых актив еще не сохранялся.
@Serializable
@SerialName(LEGACY_ROUTE + "WalletSots")
data object WalletSots

@Serializable
@SerialName(LEGACY_ROUTE + "WalletArchivalSots")
internal data object WalletArchivalSots

@Serializable
@SerialName(LEGACY_ROUTE + "WalletCells")
data class WalletCells(val tokenName: String)

@Serializable
@SerialName(LEGACY_ROUTE + "WalletArchivedCells")
data class WalletArchivedCells(val tokenName: String)

@Serializable
@SerialName(LEGACY_ROUTE + "WalletAddress")
data class WalletAddress(
    val address: String,
    val tokenName: String,
)

@Serializable
@SerialName(LEGACY_ROUTE + "WalletReceive")
data class WalletReceive(
    val addressId: Long,
    val tokenName: String,
)

@Serializable
@SerialName(LEGACY_ROUTE + "WalletSystem")
data object WalletSystem

@Serializable
@SerialName(LEGACY_ROUTE + "SystemTrx")
data object SystemTrx

@Serializable
@SerialName(LEGACY_ROUTE + "CentralAddressTransactionHistory")
data class CentralAddressTransactionHistory(val transactionId: Long? = null)
