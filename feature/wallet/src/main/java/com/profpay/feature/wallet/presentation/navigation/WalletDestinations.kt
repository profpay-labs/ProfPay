package com.profpay.feature.wallet.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.profpay.core.ui.components.connection.ConnectionIndicator
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.feature.wallet.presentation.address.WalletAddressRoute
import com.profpay.feature.wallet.presentation.archive.ArchivedCellsRoute
import com.profpay.feature.wallet.presentation.management.WalletManagementRoute
import com.profpay.feature.wallet.presentation.receive.WalletReceiveRoute
import com.profpay.feature.wallet.presentation.sots.WalletSotsRoute
import com.profpay.feature.wallet.presentation.systemtrx.SystemTrxRoute
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralHistoryRoute
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages

fun NavGraphBuilder.walletDestinations(
    navController: NavController,
    onSend: (Long, String) -> Unit,
    onDetails: (Long) -> Unit,
    onWalletSelected: () -> Unit,
    onCreateWallet: () -> Unit,
    onRecoverWallet: () -> Unit,
    receiptSheet: @Composable (AddressWithTokensLocal, TransactionSummary, String, WalletMessages, () -> Unit) -> Unit,
) {
    composable<WalletCells> {
        WalletSotsDestination(it.toRoute<WalletCells>().tokenName, navController)
    }

    composable<WalletArchivedCells> {
        WalletArchiveDestination(it.toRoute<WalletArchivedCells>().tokenName, navController)
    }

    composable<WalletSots> {
        WalletSotsDestination(TokenType.USDT.tokenName, navController)
    }

    composable<WalletArchivalSots> {
        WalletArchiveDestination(TokenType.USDT.tokenName, navController)
    }

    composable<WalletAddress> { backStackEntry ->
        val route = backStackEntry.toRoute<WalletAddress>()
        val connection = LocalConnectionIndicator.current

        WalletAddressRoute(
            address = route.address,
            tokenName = route.tokenName,
            online = connection == null,
            onConnectionDetails = { connection?.openDetails?.invoke() },
            onBack = { navController.navigateUp() },
            onSend = onSend,
            onReceive = { id, token -> navController.navigate(WalletReceive(id, token)) },
            onDetails = onDetails,
            onSystemTrx = { navController.navigate(SystemTrx) },
            receiptSheet = receiptSheet,
        )
    }

    composable<WalletReceive> { entry ->
        val route = entry.toRoute<WalletReceive>()

        WalletReceiveRoute(
            addressId = route.addressId,
            tokenName = route.tokenName,
            onBack = { navController.navigateUp() },
        )
    }

    composable<WalletSystem> {
        WalletManagementRoute(
            onBack = { navController.navigateUp() },
            onSelected = onWalletSelected,
            onCreate = onCreateWallet,
            onRecover = onRecoverWallet,
        )
    }

    composable<SystemTrx> {
        val connection = LocalConnectionIndicator.current

        SystemTrxRoute(
            whenOnline = { action -> runWhenOnline(connection, action) },
            onBack = { navController.navigateUp() },
            onHistory = {
                navController.navigate(CentralAddressTransactionHistory())
            },
        )
    }

    composable<CentralAddressTransactionHistory> { entry ->
        CentralHistoryRoute(
            initialTransactionId = entry.toRoute<CentralAddressTransactionHistory>().transactionId,
            onBack = { navController.navigateUp() },
        )
    }
}

@Composable
private fun WalletSotsDestination(tokenName: String, navController: NavController) {
    val connection = LocalConnectionIndicator.current

    WalletSotsRoute(
        initialTokenName = tokenName,
        onBack = { navController.navigateUp() },
        onAddress = { address, token -> navController.navigate(WalletAddress(address, token)) },
        onReceive = { id, token -> navController.navigate(WalletReceive(id, token)) },
        onArchive = { token -> navController.navigate(WalletArchivedCells(token)) },
        whenOnline = { action -> runWhenOnline(connection, action) },
    )
}

@Composable
private fun WalletArchiveDestination(tokenName: String, navController: NavController) {
    ArchivedCellsRoute(
        tokenName = tokenName,
        onBack = { navController.navigateUp() },
        onOpenAddress = { address, token -> navController.navigate(WalletAddress(address, token)) },
    )
}

private fun runWhenOnline(connection: ConnectionIndicator?, action: () -> Unit) {
    if (connection == null) action() else connection.openDetails()
}
