package com.profpay.wallet.presentation.navigation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Имена используются при восстановлении стека, сохранённого до переноса пакета.
private const val LEGACY_ROUTE = "com.profpay.wallet.presentation.ui.navigation.Route."

sealed interface Route {

    @Serializable
    @SerialName(LEGACY_ROUTE + "Welcome")
    data object Welcome : Route

    @Serializable
    @SerialName(LEGACY_ROUTE + "OnboardingGraph")
    data object OnboardingGraph : Route

    @Serializable
    @SerialName(LEGACY_ROUTE + "MainGraph")
    data object MainGraph : Route

    @Serializable
    @SerialName(LEGACY_ROUTE + "Wallet")
    data object Wallet : Route // Wallet tab start

    @Serializable
    @SerialName(LEGACY_ROUTE + "SettingsGraph")
    data object SettingsGraph : Route // Settings tab navigation graph

    @Serializable
    @SerialName(LEGACY_ROUTE + "WalletDetails")
    data object WalletDetails : Route // Main wallet screen

    @Serializable
    @SerialName(LEGACY_ROUTE + "SettingsDevices")
    data class SettingsDevices(
        val afterMerge: Boolean = false,
    ) : Route
}
