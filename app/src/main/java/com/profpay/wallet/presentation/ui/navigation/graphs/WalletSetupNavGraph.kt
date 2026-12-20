package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.presentation.ui.navigation.Route
import com.profpay.wallet.presentation.ui.screens.settings.WalletBackupScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.CreateNewWalletScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.CreateOrRecoverWalletScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.CreatedWalletAddingScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoverWalletScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoveringWalletAddingScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.SeedPhraseConfirmationScreen

fun NavGraphBuilder.walletSetupNavGraph(navController: NavController) {
    navigation<Route.WalletSystemOnboardingGraph>(
        startDestination = Route.WalletSystemOnboardingChoice,
    ) {
        composable<Route.WalletSystemOnboardingChoice> {
            CreateOrRecoverWalletScreen(
                goToCreateNewWallet = {
                    navController.navigate(Route.CreateWalletFromWalletSystem)
                },
                goToRecoverWallet = {
                    if (WalletSpace.current == WalletSpace.Primary) {
                        navController.navigate(Route.RestoreFromBackup)
                    } else {
                        navController.navigate(Route.RecoverWalletFromWalletSystem)
                    }
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.CreateWalletFromWalletSystem> {
            CreateNewWalletScreen(
                goToSeedPhraseConfirmation = {
                    navController.navigate(Route.SeedPhraseConfirmationFromWalletSystem)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        if (WalletSpace.current == WalletSpace.Primary) {
            composable<Route.RestoreFromBackup> {
                WalletBackupScreen(
                    restoreOnly = true,
                    onBack = { navController.navigateUp() },
                    onSeed = { navController.navigate(Route.RecoverWalletFromWalletSystem) },
                    onRestored = {
                        navController.popBackStack<Route.Wallet>(inclusive = false)
                    },
                )
            }
        }

        composable<Route.RecoverWalletFromWalletSystem> {
            RecoverWalletScreen(
                goToRecoveringWalletAdding = {
                    navController.navigate(Route.RecoveringWalletAddingFromWalletSystem)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.SeedPhraseConfirmationFromWalletSystem> {
            val origin = remember(it) { navController.getBackStackEntry<Route.CreateWalletFromWalletSystem>() }
            SeedPhraseConfirmationScreen(
                viewModel = hiltViewModel(origin),
                goToWalletAdded = {
                    navController.navigate(Route.WalletAddedFromWalletSystem)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.WalletAddedFromWalletSystem> {
            val origin = remember(it) { navController.getBackStackEntry<Route.CreateWalletFromWalletSystem>() }
            CreatedWalletAddingScreen(
                onExpired = { navController.popBackStack<Route.CreateWalletFromWalletSystem>(inclusive = false) },
                viewModel = hiltViewModel(origin),
                goToHome = {
                    navController.navigate(Route.Wallet) {
                        popUpTo<Route.Wallet> { inclusive = false }
                    }
                },
            )
        }

        composable<Route.RecoveringWalletAddingFromWalletSystem> {
            RecoveringWalletAddingScreen(
                goToBack = { navController.navigateUp() },
                goToRecoveryFile = {
                    navController.navigate(Route.SettingsDevices(afterMerge = true)) {
                        popUpTo<Route.Wallet> { inclusive = false }
                    }
                },
                goToHome = {
                    navController.navigate(Route.Wallet) {
                        popUpTo<Route.Wallet> { inclusive = false }
                    }
                },
            )
        }
    }
}
