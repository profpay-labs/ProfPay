package com.profpay.feature.transfer.presentation.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.profpay.feature.transfer.presentation.details.TransactionDetailsRoute
import com.profpay.feature.transfer.presentation.send.SendTransferRoute

fun NavGraphBuilder.transferDestinations(navController: NavController, onSystemTrx: () -> Unit) {
    composable<WalletSend> { entry ->
        val route = entry.toRoute<WalletSend>()

        SendTransferRoute(
            addressId = route.addressId,
            tokenName = route.tokenName,
            goToBack = { navController.navigateUp() },
            goToSystemTRX = onSystemTrx,
        )
    }

    composable<TransactionDetails> { entry ->
        val route = entry.toRoute<TransactionDetails>()

        TransactionDetailsRoute(
            transactionId = route.transactionId,
            focusAml = route.focusAml,
            goToBack = { navController.navigateUp() },
        )
    }
}
