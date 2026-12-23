package com.profpay.wallet.presentation.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.navigation
import com.profpay.feature.onboarding.presentation.navigation.OnboardingChoice
import com.profpay.feature.onboarding.presentation.navigation.additionalWalletGraph
import com.profpay.feature.onboarding.presentation.navigation.firstWalletDestinations
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileDialog

internal fun NavGraphBuilder.onboardingNavGraph(navController: NavController, refreshAppState: () -> Unit) {
    navigation<Route.OnboardingGraph>(startDestination = OnboardingChoice) {
        firstWalletDestinations(
            navController = navController,
            backupContent = restoreBackupContent,
            profileFileDialog = profileFileDialog,
            onWalletAdded = {
                refreshAppState()
                navController.navigate(Route.MainGraph) {
                    popUpTo<Route.OnboardingGraph> { inclusive = true }
                }
            },
        )
    }
}

internal fun NavGraphBuilder.walletSetupNavGraph(navController: NavController) {
    additionalWalletGraph(
        navController = navController,
        backupContent = restoreBackupContent,
        profileFileDialog = profileFileDialog,
        onWalletAdded = {
            navController.navigate(Route.Wallet) {
                popUpTo<Route.Wallet> { inclusive = false }
            }
        },
        onBackupRestored = { navController.popBackStack<Route.Wallet>(inclusive = false) },
        onOpenRecoveryFile = {
            navController.navigate(Route.SettingsDevices(afterMerge = true)) {
                popUpTo<Route.Wallet> { inclusive = false }
            }
        },
    )
}

private val restoreBackupContent: @Composable (() -> Unit, () -> Unit, () -> Unit) -> Unit =
    { onBack, onSeed, onRestored ->
        WalletBackupDestination(
            restoreOnly = true,
            onBack = onBack,
            onSeed = onSeed,
            onRestored = onRestored,
        )
    }

private val profileFileDialog: @Composable (Uri, () -> Unit, (CharArray) -> Unit) -> Unit =
    { file, dismiss, confirm ->
        ProfileRecoveryFileDialog(dismiss = dismiss, fileToOpen = file, confirm = confirm)
    }
