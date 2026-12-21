package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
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
import com.profpay.wallet.presentation.viewmodel.dto.TokenName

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
                goToWalletSots = { token ->
                    navController.navigate(Route.WalletCells(token))
                },
                goToTXDetailsScreen = { id ->
                    navController.navigate(Route.TransactionDetails(id))
                },
            )
        }

        composable<Route.WalletCells> {
            WalletCellsDestination(it.toRoute<Route.WalletCells>().tokenName, navController)
        }

        composable<Route.WalletArchivedCells> {
            ArchivedCellsDestination(it.toRoute<Route.WalletArchivedCells>().tokenName, navController)
        }

        composable<Route.WalletSots> {
            WalletCellsDestination(TokenName.USDT.tokenName, navController)
        }

        composable<Route.WalletArchivalSots> {
            ArchivedCellsDestination(TokenName.USDT.tokenName, navController)
        }

        // Wallet Address screen
        composable<Route.WalletAddress> {
            WalletAddressScreen(
                goToSendWalletAddress = { addressId, tokenName ->
                    navController.navigate(Route.WalletSend(addressId, tokenName))
                },
                goToBack = { navController.navigateUp() },
                goToSystemTRX = { navController.navigate(Route.SystemTrx) },
                goToTXDetailsScreen = { id -> navController.navigate(Route.TransactionDetails(id)) },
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
        composable<Route.TransactionDetails> {
            TXDetailsScreen(
                goToBack = { navController.navigateUp() },
            )
        }

        // Create or Recovery from Wallet System
        walletSetupNavGraph(navController)
    }
}

@Composable
private fun WalletCellsDestination(tokenName: String, navController: NavController) {
    WalletSotsScreen(
        initialTokenName = tokenName,
        goToBack = { navController.navigateUp() },
        goToReceive = { id, token -> navController.navigate(Route.WalletReceive(id, token)) },
        goToWalletAddress = { address, token -> navController.navigate(Route.WalletAddress(address, token)) },
        goToWalletArchivalSots = { token -> navController.navigate(Route.WalletArchivedCells(token)) },
    )
}

@Composable
private fun ArchivedCellsDestination(tokenName: String, navController: NavController) {
    WalletArchivalSotsScreen(
        tokenName = tokenName,
        goToBack = { navController.navigateUp() },
        goToWalletAddress = { address, token -> navController.navigate(Route.WalletAddress(address, token)) },
    )
}
