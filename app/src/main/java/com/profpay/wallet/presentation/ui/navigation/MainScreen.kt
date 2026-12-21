package com.profpay.wallet.presentation.ui.navigation

import android.annotation.SuppressLint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.notification.NotificationOpenViewModel
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.navigation.graphs.settingsTabNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.smartContractsTabNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.walletTabNavGraph
import com.profpay.wallet.presentation.ui.screens.settings.LoginWarning
import com.profpay.wallet.presentation.viewmodel.settings.WalletDevicesViewModel
import kotlinx.coroutines.launch

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(
    notifications: NotificationOpenViewModel,
    navController: NavHostController = rememberNavController(),
) {
    val walletPager = rememberPagerState { 2 }
    val devices = hiltViewModel<WalletDevicesViewModel>()
    val entry by navController.currentBackStackEntryAsState()

    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(lifecycle, navController, notifications, walletPager) {
        if (WalletSpace.current != WalletSpace.Primary) return@LaunchedEffect

        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            notifications.openWhenUnlocked { route ->
                if (route == Route.WalletDetails) {
                    if (navController.currentDestination?.hasRoute<Route.WalletDetails>() != true) {
                        navController.navigate(Route.WalletDetails)
                    }
                    walletPager.requestScrollToPage(1)
                } else {
                    navController.navigate(route) { launchSingleTop = true }
                }
            }
        }
    }

    Scaffold(
        bottomBar = {
            HomeBottomBar(navController, walletPager)
        },
    ) { padding ->
        CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
            Box {
                HomeNavHost(navController, walletPager, devices)

                LoginWarning(devices, viewingDevices = entry?.destination?.hasRoute<Route.SettingsDevices>() == true) {
                    navController.navigate(Route.SettingsDevices()) { launchSingleTop = true }
                }
            }
        }
    }
}

@Composable
private fun HomeNavHost(
    navController: NavHostController,
    walletPager: PagerState,
    devices: WalletDevicesViewModel,
) {
    NavHost(
        navController = navController,
        startDestination = Route.Wallet,
    ) {
        // Smart Contracts tab
        smartContractsTabNavGraph(navController)

        // Wallet/Profile tab
        walletTabNavGraph(navController, walletPager)

        // Settings tab
        settingsTabNavGraph(navController, devices)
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
            BottomBarTab.SmartContracts -> Route.SmartContractList()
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
            dest.hasRoute<Route.WalletCells>() ||
            dest.hasRoute<Route.SettingsNotifications>() ||
            dest.hasRoute<Route.SettingsSecurity>() ||
            dest.hasRoute<Route.WalletBackups>() ||
            dest.hasRoute<Route.SettingsDevices>() ||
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
                it.hasRoute<Route.WalletSots>() ||
                it.hasRoute<Route.WalletCells>()
        }
        BottomBarTab.SmartContracts -> destination.hierarchy.any {
            it.hasRoute<Route.SmartContractList>()
        }
        BottomBarTab.Settings -> destination.hierarchy.any {
            it.hasRoute<Route.SettingsGraph>() ||
                it.hasRoute<Route.Settings>() ||
                it.hasRoute<Route.SettingsNotifications>() ||
                it.hasRoute<Route.SettingsSecurity>() ||
                it.hasRoute<Route.WalletBackups>() ||
                it.hasRoute<Route.SettingsAccount>() ||
                it.hasRoute<Route.SettingsAml>()
        }
    }
}
