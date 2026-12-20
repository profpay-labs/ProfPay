package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.profpay.wallet.notification.NotificationOpenViewModel
import com.profpay.wallet.presentation.ui.navigation.MainScreen
import com.profpay.wallet.presentation.ui.navigation.Route

fun NavGraphBuilder.mainNavGraph(notifications: NotificationOpenViewModel) {
    composable<Route.MainGraph> {
        MainScreen(notifications = notifications)
    }
}
