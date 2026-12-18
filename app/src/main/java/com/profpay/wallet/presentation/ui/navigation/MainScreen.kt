package com.profpay.wallet.presentation.ui.navigation

import android.annotation.SuppressLint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.navigation.graphs.settingsTabNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.smartContractsTabNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.walletTabNavGraph
import kotlinx.coroutines.launch

@RequiresApi(Build.VERSION_CODES.S)
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(navController: NavHostController = rememberNavController()) {
    val walletPager = rememberPagerState { 2 }

    Scaffold(
        bottomBar = {
            HomeBottomBar(navController, walletPager)
        },
    ) { padding ->
        CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
            HomeNavHost(navController, walletPager)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun HomeNavHost(navController: NavHostController, walletPager: PagerState) {
    NavHost(
        navController = navController,
        startDestination = Route.Wallet,
    ) {
        // Smart Contracts tab
        smartContractsTabNavGraph(navController)

        // Wallet/Profile tab
        walletTabNavGraph(navController, walletPager)

        // Settings tab
        settingsTabNavGraph(navController)
    }
}

@Composable
internal fun HomeBottomBar(navController: NavHostController, walletPager: PagerState) {
    val entry by navController.currentBackStackEntryAsState()
    val destination = entry?.destination
    if (!shouldShowBottomBar(destination)) return

    val scope = rememberCoroutineScope()
    val selectedTab = BottomBarTab.entries.firstOrNull { isTabSelected(destination, it) }

    WalletBottomBar(selectedTab) { tab ->
        val current = navController.currentDestination ?: return@WalletBottomBar

        if (!isTabSelected(current, tab)) {
            navController.navigate(tab.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            return@WalletBottomBar
        }

        // Для повторного нажатия нужен экран внутри графа. Сам граф не бывает текущим экраном.
        val root = when (tab) {
            BottomBarTab.Profile -> Route.WalletDetails
            BottomBarTab.Settings -> Route.Settings
            BottomBarTab.SmartContracts -> Route.SmartContractList
        }

        if (!current.hasRoute(root::class)) {
            if (tab == BottomBarTab.Profile) walletPager.requestScrollToPage(0)
            navController.popBackStack(root, inclusive = false)
        } else if (tab == BottomBarTab.Profile && walletPager.currentPage != 0) {
            scope.launch { walletPager.animateScrollToPage(0) }
        }
    }
}

private fun shouldShowBottomBar(destination: NavDestination?): Boolean {
    if (destination == null) return false

    // Показываем bottom bar для основных табов и их вложенных экранов
    return destination.hierarchy.any { dest ->
        dest.hasRoute<Route.Wallet>() ||
            dest.hasRoute<Route.SmartContractList>() ||
            dest.hasRoute<Route.Settings>() ||
            dest.hasRoute<Route.WalletDetails>() ||
            dest.hasRoute<Route.WalletSots>() ||
            dest.hasRoute<Route.SettingsNotifications>() ||
            dest.hasRoute<Route.SettingsSecurity>() ||
            dest.hasRoute<Route.SettingsAccount>() ||
            dest.hasRoute<Route.SettingsAml>()
    }
}

private fun isTabSelected(destination: NavDestination?, tab: BottomBarTab): Boolean {
    if (destination == null) return false

    return when (tab) {
        BottomBarTab.Profile -> destination.hierarchy.any {
            it.hasRoute<Route.Wallet>() ||
                it.hasRoute<Route.WalletDetails>() ||
                it.hasRoute<Route.WalletSots>()
        }
        BottomBarTab.SmartContracts -> destination.hierarchy.any {
            it.hasRoute<Route.SmartContractList>()
        }
        BottomBarTab.Settings -> destination.hierarchy.any {
            it.hasRoute<Route.SettingsGraph>() ||
                it.hasRoute<Route.Settings>() ||
                it.hasRoute<Route.SettingsNotifications>() ||
                it.hasRoute<Route.SettingsSecurity>() ||
                it.hasRoute<Route.SettingsAccount>() ||
                it.hasRoute<Route.SettingsAml>()
        }
    }
}
