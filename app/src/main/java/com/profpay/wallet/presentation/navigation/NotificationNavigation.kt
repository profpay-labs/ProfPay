package com.profpay.wallet.presentation.navigation

import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import com.profpay.feature.contract.presentation.navigation.openContractFromNotification
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.feature.wallet.presentation.navigation.CentralAddressTransactionHistory
import com.profpay.wallet.notification.NotificationTarget

internal fun NavHostController.navigateToNotification(
    target: NotificationTarget,
    onWalletHistory: () -> Unit = {},
) {
    when (target) {
        NotificationTarget.WalletHistory -> {
            if (currentDestination?.hasRoute<Route.WalletDetails>() != true) {
                navigate(Route.WalletDetails)
            }

            onWalletHistory()
        }

        NotificationTarget.Devices -> navigate(Route.SettingsDevices()) { launchSingleTop = true }

        is NotificationTarget.SystemTrxTransfer -> {
            navigate(CentralAddressTransactionHistory(target.transactionId)) { launchSingleTop = true }
        }

        is NotificationTarget.Transfer -> navigateToTransfer(target)

        is NotificationTarget.Contract -> openContractFromNotification(target.dealId)
    }
}

private fun NavHostController.navigateToTransfer(target: NotificationTarget.Transfer) {
    val route = TransactionDetails(target.transactionId, target.focusAml)
    val current = currentBackStackEntry

    // singleTop сохраняет ViewModel с аргументами предыдущей операции.
    val replaceDetails = current?.destination?.hasRoute<TransactionDetails>() == true &&
        current.toRoute<TransactionDetails>() != route

    navigate(route) {
        if (replaceDetails) {
            popUpTo<TransactionDetails> { inclusive = true }
        }

        launchSingleTop = true
    }
}
