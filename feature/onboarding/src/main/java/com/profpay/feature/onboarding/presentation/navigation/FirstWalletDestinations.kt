package com.profpay.feature.onboarding.presentation.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.profpay.core.common.WalletSpace
import com.profpay.feature.onboarding.presentation.choice.WalletChoiceRoute
import com.profpay.feature.onboarding.presentation.components.LocalOnboardingConnection
import com.profpay.feature.onboarding.presentation.create.CreatedWalletRoute
import com.profpay.feature.onboarding.presentation.recovery.RecoveryConfirmationRoute
import com.profpay.feature.onboarding.presentation.recovery.input.RecoverWalletRoute
import com.profpay.feature.onboarding.presentation.seed.CreateNewWalletRoute
import com.profpay.feature.onboarding.presentation.seed.SeedConfirmationRoute

fun NavGraphBuilder.firstWalletDestinations(
    navController: NavController,
    backupContent: @Composable (onBack: () -> Unit, onSeed: () -> Unit, onRestored: () -> Unit) -> Unit,
    profileFileDialog: @Composable (Uri, dismiss: () -> Unit, confirm: (CharArray) -> Unit) -> Unit,
    onWalletAdded: () -> Unit,
) {
    composable<OnboardingChoice> {
        WalletChoiceRoute(
            goToCreateNewWallet = {
                navController.navigate(CreateWallet)
            },
            goToRecoverWallet = {
                if (WalletSpace.current == WalletSpace.Primary) {
                    navController.navigate(RestoreFromBackup)
                } else {
                    navController.navigate(RecoverWallet)
                }
            },
            goToBack = {},
        )
        BackHandler { }
    }

    composable<CreateWallet> {
        CreateNewWalletRoute(
            goToSeedPhraseConfirmation = {
                navController.navigate(SeedPhraseConfirmation)
            },
            goToBack = { navController.navigateUp() },
        )
    }

    if (WalletSpace.current == WalletSpace.Primary) {
        composable<RestoreFromBackup> {
            backupContent(
                { navController.navigateUp() },
                { navController.navigate(RecoverWallet) },
                onWalletAdded,
            )
        }
    }

    composable<RecoverWallet> {
        RecoverWalletRoute(
            goToRecoveringWalletAdding = {
                navController.navigate(WalletRecoveryProgress)
            },
            goToBack = { navController.navigateUp() },
        )
    }

    composable<SeedPhraseConfirmation> {
        val origin = remember(it) { navController.getBackStackEntry<CreateWallet>() }
        SeedConfirmationRoute(
            viewModel = hiltViewModel(origin),
            goToWalletAdded = {
                navController.navigate(WalletCreated)
            },
            goToBack = { navController.navigateUp() },
        )
    }

    composable<WalletCreated> {
        val origin = remember(it) { navController.getBackStackEntry<CreateWallet>() }
        CreatedWalletRoute(
            whenOnline = LocalOnboardingConnection.current.whenOnline,
            onExpired = { navController.popBackStack<CreateWallet>(inclusive = false) },
            viewModel = hiltViewModel(origin),
            goToHome = onWalletAdded,
        )
    }

    composable<WalletRecoveryProgress> {
        RecoveryConfirmationRoute(
            profileFileDialog = profileFileDialog,
            goToBack = { navController.navigateUp() },
            goToHome = onWalletAdded,
        )
    }
}
