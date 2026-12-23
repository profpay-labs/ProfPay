package com.profpay.wallet.presentation.navigation

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.profpay.feature.home.presentation.HomeConnection
import com.profpay.feature.home.presentation.HomeRoute
import com.profpay.feature.onboarding.presentation.navigation.openWalletCreation
import com.profpay.feature.onboarding.presentation.navigation.openWalletRecovery
import com.profpay.feature.transfer.presentation.model.TransferErrorMapper
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.feature.transfer.presentation.navigation.WalletSend
import com.profpay.feature.transfer.presentation.navigation.transferDestinations
import com.profpay.feature.transfer.presentation.receipt.ReceiptTransferSheet
import com.profpay.feature.wallet.presentation.navigation.SystemTrx
import com.profpay.feature.wallet.presentation.navigation.WalletCells
import com.profpay.feature.wallet.presentation.navigation.WalletSystem
import com.profpay.feature.wallet.presentation.navigation.walletDestinations
import com.profpay.wallet.presentation.connection.LocalConnection
import com.profpay.wallet.presentation.connection.status
import com.profpay.wallet.presentation.connection.title

internal fun NavGraphBuilder.walletTabNavGraph(navController: NavController, walletPager: PagerState) {
    navigation<Route.Wallet>(startDestination = Route.WalletDetails) {
        composable<Route.WalletDetails> {
            HomeRoute(
                connection = homeConnection(),
                describePartial = { TransferErrorMapper.previous(it).message },
                pagerState = walletPager,
                onSend = { addressId, tokenName -> navController.navigate(WalletSend(addressId, tokenName)) },
                onWallets = { navController.navigate(WalletSystem) },
                onSystemTrx = { navController.navigate(SystemTrx) },
                onTokenClick = { token -> navController.navigate(WalletCells(token)) },
                onTransactionClick = { id -> navController.navigate(TransactionDetails(id)) },
            )
        }

        walletDestinations(
            navController = navController,
            onSend = { id, token -> navController.navigate(WalletSend(id, token)) },
            onDetails = { id -> navController.navigate(TransactionDetails(id)) },
            onWalletSelected = {
                navController.navigate(Route.Wallet) {
                    popUpTo<Route.Wallet> { inclusive = false }
                }
            },
            onCreateWallet = navController::openWalletCreation,
            onRecoverWallet = navController::openWalletRecovery,
            receiptSheet = { entry, transfer, source, messages, dismiss ->
                ReceiptTransferSheet(
                    addressWithTokens = entry,
                    transaction = transfer,
                    source = source,
                    connectionError = LocalConnection.current.issue?.title,
                    messages = messages,
                    onDismiss = dismiss,
                )
            },
        )

        transferDestinations(navController, onSystemTrx = { navController.navigate(SystemTrx) })
        walletSetupNavGraph(navController)
    }
}

@Composable
internal fun homeConnection(): HomeConnection {
    val connection = LocalConnection.current

    return HomeConnection(
        issue = connection.issue,
        status = { it.status },
        details = connection.details,
        retry = connection.retry,
    )
}
