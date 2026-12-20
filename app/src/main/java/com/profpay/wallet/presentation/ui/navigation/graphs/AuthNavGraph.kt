package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.profpay.wallet.presentation.ui.navigation.Route
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.WelcomingScreen

fun NavGraphBuilder.authNavGraph(navController: NavController) {
    composable<Route.Welcome> {
        WelcomingScreen {
            navController.navigate(Route.OnboardingGraph) {
                popUpTo(Route.Welcome) { inclusive = true }
                launchSingleTop = true
            }
        }
    }
}
