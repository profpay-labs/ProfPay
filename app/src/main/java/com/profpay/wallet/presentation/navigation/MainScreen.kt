package com.profpay.wallet.presentation.navigation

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
import com.profpay.feature.contract.presentation.navigation.SmartContractList
import com.profpay.feature.contract.presentation.navigation.contractDestinations
import com.profpay.feature.settings.presentation.navigation.SettingsAccount
import com.profpay.feature.settings.presentation.navigation.SettingsAml
import com.profpay.feature.settings.presentation.navigation.SettingsHome
import com.profpay.feature.settings.presentation.navigation.SettingsNotifications
import com.profpay.feature.settings.presentation.navigation.SettingsSecurity
import com.profpay.feature.settings.presentation.navigation.WalletBackups
import com.profpay.feature.settings.presentation.security.devices.WalletDevicesViewModel
import com.profpay.feature.settings.presentation.security.devices.notices.LoginWarning
import com.profpay.feature.wallet.presentation.navigation.SystemTrx
import com.profpay.feature.wallet.presentation.navigation.WalletCells
import com.profpay.feature.wallet.presentation.navigation.WalletSots
import com.profpay.wallet.notification.NotificationOpenViewModel
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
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
            notifications.openWhenUnlocked { target ->
                navController.navigateToNotification(target) { walletPager.requestScrollToPage(1) }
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
        contractDestinations(onSystemTrx = { navController.navigate(SystemTrx) })

        // Wallet/Profile tab
        walletTabNavGraph(navController, walletPager)

        // Settings tab
        settingsTabNavGraph(navController) { devices }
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
            val route = when (tab) {
                BottomBarTab.Profile -> Route.Wallet
                BottomBarTab.Settings -> Route.SettingsGraph
                BottomBarTab.SmartContracts -> SmartContractList()
            }

            navController.navigate(route) {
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
            BottomBarTab.Settings -> SettingsHome
            BottomBarTab.SmartContracts -> SmartContractList()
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
            dest.hasRoute<SmartContractList>() ||
            dest.hasRoute<SettingsHome>() ||
            dest.hasRoute<Route.WalletDetails>() ||
            dest.hasRoute<WalletSots>() ||
            dest.hasRoute<WalletCells>() ||
            dest.hasRoute<SettingsNotifications>() ||
            dest.hasRoute<SettingsSecurity>() ||
            dest.hasRoute<WalletBackups>() ||
            dest.hasRoute<Route.SettingsDevices>() ||
            dest.hasRoute<SettingsAccount>() ||
            dest.hasRoute<SettingsAml>()
    }
}

private fun isTabSelected(destination: NavDestination?, tab: BottomBarTab): Boolean {
    if (destination == null) return false

    return when (tab) {
        BottomBarTab.Profile -> destination.hierarchy.any {
            it.hasRoute<Route.Wallet>() ||
                it.hasRoute<Route.WalletDetails>() ||
                it.hasRoute<WalletSots>() ||
                it.hasRoute<WalletCells>()
        }
        BottomBarTab.SmartContracts -> destination.hierarchy.any {
            it.hasRoute<SmartContractList>()
        }
        BottomBarTab.Settings -> destination.hierarchy.any {
            it.hasRoute<Route.SettingsGraph>() ||
                it.hasRoute<SettingsHome>() ||
                it.hasRoute<SettingsNotifications>() ||
                it.hasRoute<SettingsSecurity>() ||
                it.hasRoute<WalletBackups>() ||
                it.hasRoute<SettingsAccount>() ||
                it.hasRoute<SettingsAml>()
        }
    }
}
