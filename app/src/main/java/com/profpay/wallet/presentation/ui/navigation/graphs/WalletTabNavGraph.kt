package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.compose.foundation.pager.PagerState
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import com.profpay.wallet.presentation.ui.navigation.Route
import com.profpay.wallet.presentation.ui.screens.wallet.CentralAddressTxHistoryScreen
import com.profpay.wallet.presentation.ui.screens.wallet.ReceiveFromWalletSotsScreen
import com.profpay.wallet.presentation.ui.screens.wallet.SendFromWalletInfoScreen
import com.profpay.wallet.presentation.ui.screens.wallet.TXDetailsScreen
import com.profpay.wallet.presentation.ui.screens.wallet.WalletAddressScreen
import com.profpay.wallet.presentation.ui.screens.wallet.WalletArchivalSotsScreen
import com.profpay.wallet.presentation.ui.screens.wallet.WalletInfoScreen
import com.profpay.wallet.presentation.ui.screens.wallet.WalletSotsScreen
import com.profpay.wallet.presentation.ui.screens.wallet.WalletSystemScreen
import com.profpay.wallet.presentation.ui.screens.wallet.WalletSystemTRXScreen

fun NavGraphBuilder.walletTabNavGraph(navController: NavController, walletPager: PagerState) {
    navigation<Route.Wallet>(
        startDestination = Route.WalletDetails,
    ) {
        // Main Wallet screen
        composable<Route.WalletDetails> {
            WalletInfoScreen(
                pagerState = walletPager,
                goToSendWalletInfo = { addressId, tokenName ->
                    navController.navigate(Route.WalletSend(addressId, tokenName))
                },
                goToWalletSystem = {
                    navController.navigate(Route.WalletSystem)
                },
                goToWalletSystemTRX = {
                    navController.navigate(Route.SystemTrx)
                },
                goToWalletSots = {
                    navController.navigate(Route.WalletSots)
                },
                goToTXDetailsScreen = {
                    navController.navigate(Route.TransactionDetails())
                },
            )
        }

        // Wallet Sots screen
        composable<Route.WalletSots> {
            WalletSotsScreen(
                goToWalletAddress = {
                    // Note: WalletAddressScreen читает address из SharedPreferences
                    navController.navigate(Route.WalletAddress("", ""))
                },
                goToWalletArchivalSots = {
                    navController.navigate(Route.WalletArchivalSots)
                },
                goToBack = { navController.navigateUp() },
                goToReceive = { id, token -> navController.navigate(Route.WalletReceive(id, token)) },
            )
        }

        // Archival Sots
        composable<Route.WalletArchivalSots> {
            WalletArchivalSotsScreen(
                goToBack = { navController.navigateUp() },
                goToWalletAddress = {
                    navController.navigate(Route.WalletAddress("", ""))
                },
            )
        }

        // Wallet Address screen
        composable<Route.WalletAddress> {
            WalletAddressScreen(
                goToSendWalletAddress = { addressId, tokenName ->
                    navController.navigate(Route.WalletSend(addressId, tokenName))
                },
                goToBack = { navController.navigateUp() },
                goToSystemTRX = { navController.navigate(Route.SystemTrx) },
                goToTXDetailsScreen = { navController.navigate(Route.TransactionDetails()) },
                goToReceive = { id, token -> navController.navigate(Route.WalletReceive(id, token)) },
            )
        }

        // Send from wallet
        composable<Route.WalletSend> { backStackEntry ->
            val route = backStackEntry.toRoute<Route.WalletSend>()
            SendFromWalletInfoScreen(
                addressId = route.addressId,
                tokenName = route.tokenName,
                goToBack = { navController.navigateUp() },
                goToSystemTRX = { navController.navigate(Route.SystemTrx) },
            )
        }

        // Receive screen
        composable<Route.WalletReceive> {
            ReceiveFromWalletSotsScreen(
                goToBack = { navController.navigateUp() },
            )
        }

        // Wallet System
        composable<Route.WalletSystem> {
            WalletSystemScreen(
                goToBack = { navController.navigateUp() },
                goToWalletInfo = {
                    navController.navigate(Route.Wallet) {
                        popUpTo<Route.Wallet> { inclusive = false }
                    }
                },
                onCreate = { navController.navigate(Route.CreateWalletFromWalletSystem) },
                onRecover = { navController.navigate(Route.RecoverWalletFromWalletSystem) },
            )
        }

        // System TRX
        composable<Route.SystemTrx> {
            WalletSystemTRXScreen(
                goToBack = { navController.navigateUp() },
                goToCentralAddressTxHistory = {
                    navController.navigate(Route.CentralAddressTransactionHistory())
                },
            )
        }

        // Central Address Tx History
        composable<Route.CentralAddressTransactionHistory> { entry ->
            CentralAddressTxHistoryScreen(
                initialTransactionId = entry.toRoute<Route.CentralAddressTransactionHistory>().transactionId,
                goToBack = { navController.navigateUp() },
            )
        }

        // Transaction Details
        composable<Route.TransactionDetails> { entry ->
            val route = entry.toRoute<Route.TransactionDetails>()
            TXDetailsScreen(
                initialTransactionId = route.transactionId,
                focusAml = route.focusAml,
                goToBack = { navController.navigateUp() },
            )
        }

        // Create or Recovery from Wallet System
        walletSetupNavGraph(navController)
    }
}
