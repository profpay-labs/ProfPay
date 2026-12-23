package com.profpay.feature.onboarding.presentation.navigation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Navigation сохраняет идентификаторы старых экранов в стеке. Имена сериализации остаются прежними.
private const val LEGACY_ROUTE = "com.profpay.wallet.presentation.ui.navigation.Route."

@Serializable
@SerialName(LEGACY_ROUTE + "OnboardingChoice")
data object OnboardingChoice

@Serializable
@SerialName(LEGACY_ROUTE + "RestoreFromBackup")
internal data object RestoreFromBackup

@Serializable
@SerialName(LEGACY_ROUTE + "CreateWallet")
internal data object CreateWallet

@Serializable
@SerialName(LEGACY_ROUTE + "RecoverWallet")
internal data object RecoverWallet

@Serializable
@SerialName(LEGACY_ROUTE + "SeedPhraseConfirmation")
internal data object SeedPhraseConfirmation

@Serializable
@SerialName(LEGACY_ROUTE + "WalletCreated")
internal data object WalletCreated

@Serializable
@SerialName(LEGACY_ROUTE + "WalletRecoveryProgress")
internal data object WalletRecoveryProgress

@Serializable
@SerialName(LEGACY_ROUTE + "WalletSystemOnboardingGraph")
internal data object WalletSystemOnboardingGraph

@Serializable
@SerialName(LEGACY_ROUTE + "WalletSystemOnboardingChoice")
internal data object WalletSystemOnboardingChoice

@Serializable
@SerialName(LEGACY_ROUTE + "CreateWalletFromWalletSystem")
internal data object CreateWalletFromWalletSystem

@Serializable
@SerialName(LEGACY_ROUTE + "RecoverWalletFromWalletSystem")
internal data object RecoverWalletFromWalletSystem

@Serializable
@SerialName(LEGACY_ROUTE + "SeedPhraseConfirmationFromWalletSystem")
internal data object SeedPhraseConfirmationFromWalletSystem

@Serializable
@SerialName(LEGACY_ROUTE + "WalletAddedFromWalletSystem")
internal data object WalletAddedFromWalletSystem

@Serializable
@SerialName(LEGACY_ROUTE + "RecoveringWalletAddingFromWalletSystem")
internal data object RecoveringWalletAddingFromWalletSystem
