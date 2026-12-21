// Обновить файл: app/src/main/java/com/profpay/wallet/ui/navigation/Routes.kt

package com.profpay.wallet.presentation.ui.navigation

import kotlinx.serialization.Serializable

/**
 * Type-safe navigation routes using Kotlin Serialization.
 */
sealed interface Route {

    @Serializable
    data object Welcome : Route

    @Serializable
    data object BlockedApp : Route

    @Serializable
    data object OnboardingGraph : Route

    @Serializable
    data object OnboardingChoice : Route

    @Serializable
    data object RestoreFromBackup : Route

    @Serializable
    data object WalletBackups : Route

    @Serializable
    data object CreateWallet : Route

    @Serializable
    data object RecoverWallet : Route

    @Serializable
    data object SeedPhraseConfirmation : Route

    @Serializable
    data object WalletCreated : Route

    @Serializable
    data object WalletRecoveryProgress : Route

    @Serializable
    data object MainGraph : Route

    @Serializable
    data object Wallet : Route // Wallet tab start

    @Serializable
    data class SmartContractList(val dealId: Long? = null) : Route // Smart contracts tab start

    @Serializable
    data object SettingsGraph : Route // Settings tab navigation graph

    @Serializable
    data object Settings : Route // Settings tab start

    @Serializable
    data object WalletDetails : Route // Main wallet screen

    // Эти маршруты нужны для стека, сохранённого до передачи токена в аргументах.
    @Serializable
    data object WalletSots : Route

    @Serializable
    data object WalletArchivalSots : Route

    @Serializable
    data class WalletCells(val tokenName: String) : Route

    @Serializable
    data class WalletArchivedCells(val tokenName: String) : Route

    @Serializable
    data class WalletAddress(
        val address: String,
        val tokenName: String,
    ) : Route

    @Serializable
    data class WalletSend(
        val addressId: Long,
        val tokenName: String,
    ) : Route

    @Serializable
    data class WalletReceive(
        val addressId: Long,
        val tokenName: String,
    ) : Route

    @Serializable
    data object WalletSystem : Route

    @Serializable
    data object SystemTrx : Route

    @Serializable
    data class CentralAddressTransactionHistory(val transactionId: Long? = null) : Route

    @Serializable
    data class TransactionDetails(val transactionId: Long? = null, val focusAml: Boolean = false) : Route

    @Serializable
    data object WalletSystemOnboardingGraph : Route

    @Serializable
    data object WalletSystemOnboardingChoice : Route

    @Serializable
    data object CreateWalletFromWalletSystem : Route

    @Serializable
    data object RecoverWalletFromWalletSystem : Route

    @Serializable
    data object SeedPhraseConfirmationFromWalletSystem : Route

    @Serializable
    data object WalletAddedFromWalletSystem : Route

    @Serializable
    data object RecoveringWalletAddingFromWalletSystem : Route

    @Serializable
    data object SettingsNotifications : Route

    @Serializable
    data object SettingsSecurity : Route

    @Serializable
    data class SettingsDevices(
        val afterMerge: Boolean = false,
    ) : Route

    @Serializable
    data object SettingsAccount : Route

    @Serializable
    data object SettingsAml : Route

    @Serializable
    data object SettingsEmergency : Route

    @Serializable
    data object SettingsPinChange : Route

    @Serializable
    data object SettingsPinCreate : Route
}
