package com.profpay.feature.onboarding.presentation.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.navigation
import com.profpay.core.common.WalletSpace
import com.profpay.feature.onboarding.presentation.choice.WalletChoiceRoute
import com.profpay.feature.onboarding.presentation.components.LocalOnboardingConnection
import com.profpay.feature.onboarding.presentation.create.CreatedWalletRoute
import com.profpay.feature.onboarding.presentation.recovery.RecoveryConfirmationRoute
import com.profpay.feature.onboarding.presentation.recovery.input.RecoverWalletRoute
import com.profpay.feature.onboarding.presentation.seed.CreateNewWalletRoute
import com.profpay.feature.onboarding.presentation.seed.SeedConfirmationRoute

fun NavGraphBuilder.additionalWalletGraph(
    navController: NavController,
    backupContent: @Composable (onBack: () -> Unit, onSeed: () -> Unit, onRestored: () -> Unit) -> Unit,
    profileFileDialog: @Composable (Uri, dismiss: () -> Unit, confirm: (CharArray) -> Unit) -> Unit,
    onWalletAdded: () -> Unit,
    onBackupRestored: () -> Unit,
    onOpenRecoveryFile: () -> Unit,
) {
    navigation<WalletSystemOnboardingGraph>(
        startDestination = WalletSystemOnboardingChoice,
    ) {
        composable<WalletSystemOnboardingChoice> {
            WalletChoiceRoute(
                goToCreateNewWallet = {
                    navController.navigate(CreateWalletFromWalletSystem)
                },
                goToRecoverWallet = {
                    if (WalletSpace.current == WalletSpace.Primary) {
                        navController.navigate(RestoreFromBackup)
                    } else {
                        navController.navigate(RecoverWalletFromWalletSystem)
                    }
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<CreateWalletFromWalletSystem> {
            CreateNewWalletRoute(
                goToSeedPhraseConfirmation = {
                    navController.navigate(SeedPhraseConfirmationFromWalletSystem)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        if (WalletSpace.current == WalletSpace.Primary) {
            composable<RestoreFromBackup> {
                backupContent(
                    { navController.navigateUp() },
                    { navController.navigate(RecoverWalletFromWalletSystem) },
                    onBackupRestored,
                )
            }
        }

        composable<RecoverWalletFromWalletSystem> {
            RecoverWalletRoute(
                goToRecoveringWalletAdding = {
                    navController.navigate(RecoveringWalletAddingFromWalletSystem)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<SeedPhraseConfirmationFromWalletSystem> {
            val origin = remember(it) { navController.getBackStackEntry<CreateWalletFromWalletSystem>() }
            SeedConfirmationRoute(
                viewModel = hiltViewModel(origin),
                goToWalletAdded = {
                    navController.navigate(WalletAddedFromWalletSystem)
                },
                goToBack = { navController.navigateUp() },
            )
        }

        composable<WalletAddedFromWalletSystem> {
            val origin = remember(it) { navController.getBackStackEntry<CreateWalletFromWalletSystem>() }
            CreatedWalletRoute(
                whenOnline = LocalOnboardingConnection.current.whenOnline,
                onExpired = { navController.popBackStack<CreateWalletFromWalletSystem>(inclusive = false) },
                viewModel = hiltViewModel(origin),
                goToHome = onWalletAdded,
            )
        }

        composable<RecoveringWalletAddingFromWalletSystem> {
            RecoveryConfirmationRoute(
                profileFileDialog = profileFileDialog,
                goToBack = { navController.navigateUp() },
                goToRecoveryFile = onOpenRecoveryFile,
                goToHome = onWalletAdded,
            )
        }
    }
}

fun NavController.openWalletCreation() = navigate(CreateWalletFromWalletSystem)

fun NavController.openWalletRecovery() = navigate(RecoverWalletFromWalletSystem)
