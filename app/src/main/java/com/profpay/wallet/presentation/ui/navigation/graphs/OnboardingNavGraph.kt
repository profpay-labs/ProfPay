package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.presentation.ui.navigation.Route
import com.profpay.wallet.presentation.ui.screens.settings.WalletBackupScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.CreateNewWalletScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.CreateOrRecoverWalletScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.CreatedWalletAddingScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoverWalletScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoveringWalletAddingScreen
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.SeedPhraseConfirmationScreen

fun NavGraphBuilder.onboardingNavGraph(navController: NavController, onWalletAdded: () -> Unit) {
    navigation<Route.OnboardingGraph>(
        startDestination = Route.OnboardingChoice,
    ) {
        composable<Route.OnboardingChoice> {
            CreateOrRecoverWalletScreen(
                goToCreateNewWallet = {
                    navController.navigate(Route.CreateWallet)
                },
                goToRecoverWallet = {
                    if (WalletSpace.current == WalletSpace.Primary) {
                        navController.navigate(Route.RestoreFromBackup)
                    } else {
                        navController.navigate(Route.RecoverWallet)
                    }
                },
                goToBack = {},
            )
            BackHandler { }
        }

        composable<Route.CreateWallet> {
            CreateNewWalletScreen(
                goToSeedPhraseConfirmation = {
                    navController.navigate(Route.SeedPhraseConfirmation)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        if (WalletSpace.current == WalletSpace.Primary) {
            composable<Route.RestoreFromBackup> {
                WalletBackupScreen(
                    restoreOnly = true,
                    onBack = { navController.navigateUp() },
                    onSeed = { navController.navigate(Route.RecoverWallet) },
                    onRestored = {
                        onWalletAdded()
                        navController.navigate(Route.MainGraph) {
                            popUpTo<Route.OnboardingGraph> { inclusive = true }
                        }
                    },
                )
            }
        }

        composable<Route.RecoverWallet> {
            RecoverWalletScreen(
                goToRecoveringWalletAdding = {
                    navController.navigate(Route.WalletRecoveryProgress)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.SeedPhraseConfirmation> {
            val origin = remember(it) { navController.getBackStackEntry<Route.CreateWallet>() }
            SeedPhraseConfirmationScreen(
                viewModel = hiltViewModel(origin),
                goToWalletAdded = {
                    navController.navigate(Route.WalletCreated)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.WalletCreated> {
            val origin = remember(it) { navController.getBackStackEntry<Route.CreateWallet>() }
            CreatedWalletAddingScreen(
                onExpired = { navController.popBackStack<Route.CreateWallet>(inclusive = false) },
                viewModel = hiltViewModel(origin),
                goToHome = {
                    onWalletAdded()
                    navController.navigate(Route.MainGraph) {
                        popUpTo<Route.OnboardingGraph> { inclusive = true }
                    }
                },
            )
        }

        composable<Route.WalletRecoveryProgress> {
            RecoveringWalletAddingScreen(
                goToBack = { navController.navigateUp() },
                goToHome = {
                    onWalletAdded()
                    navController.navigate(Route.MainGraph) {
                        popUpTo<Route.OnboardingGraph> { inclusive = true }
                    }
                },
            )
        }
    }
}
