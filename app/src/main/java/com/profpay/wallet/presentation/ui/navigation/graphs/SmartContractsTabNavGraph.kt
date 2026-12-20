package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.profpay.wallet.presentation.ui.navigation.Route
import com.profpay.wallet.presentation.ui.screens.SmartListScreen

fun NavGraphBuilder.smartContractsTabNavGraph(navController: NavController) {
    composable<Route.SmartContractList> { entry ->
        SmartListScreen(
            initialDealId = entry.toRoute<Route.SmartContractList>().dealId,
            goToSystemTRX = {
                navController.navigate(Route.SystemTrx)
            },
        )
    }
}
