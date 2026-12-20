package com.profpay.wallet.presentation.ui.navigation.graphs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.presentation.ui.navigation.Route
import com.profpay.wallet.presentation.ui.screens.lockScreen.CreateLockScreen
import com.profpay.wallet.presentation.ui.screens.lockScreen.LockScreen
import com.profpay.wallet.presentation.ui.screens.settings.EmergencyScreen
import com.profpay.wallet.presentation.ui.screens.settings.SettingsAccountScreen
import com.profpay.wallet.presentation.ui.screens.settings.SettingsAmlScreen
import com.profpay.wallet.presentation.ui.screens.settings.SettingsDevicesScreen
import com.profpay.wallet.presentation.ui.screens.settings.SettingsNotificationsScreen
import com.profpay.wallet.presentation.ui.screens.settings.SettingsScreen
import com.profpay.wallet.presentation.ui.screens.settings.SettingsSecurityScreen
import com.profpay.wallet.presentation.ui.screens.settings.WalletBackupScreen
import com.profpay.wallet.presentation.viewmodel.settings.SettingsViewModel
import com.profpay.wallet.presentation.viewmodel.settings.WalletDevicesViewModel

fun NavGraphBuilder.settingsTabNavGraph(navController: NavController, devices: WalletDevicesViewModel) {
    navigation<Route.SettingsGraph>(
        startDestination = Route.Settings,
    ) {
        composable<Route.Settings> { entry ->
            SettingsScreen(
                viewModel = navController.settingsViewModel(entry),
                goToSettingsNotifications = {
                    navController.navigate(Route.SettingsNotifications)
                },
                goToSettingsSecurity = {
                    navController.navigate(Route.SettingsSecurity)
                },
                goToSettingsAccount = {
                    navController.navigate(Route.SettingsAccount)
                },
                goToSettingsAml = {
                    navController.navigate(Route.SettingsAml)
                },
            )
        }

        composable<Route.SettingsAccount> {
            SettingsAccountScreen(
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.SettingsNotifications> { entry ->
            SettingsNotificationsScreen(
                viewModel = navController.settingsViewModel(entry),
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.SettingsSecurity> {
            SettingsSecurityScreen(
                goToBack = { navController.navigateUp() },
                goToLock = { navController.navigate(Route.SettingsPinChange) },
                goToEmergency = { navController.navigate(Route.SettingsEmergency) },
                goToDevices = { navController.navigate(Route.SettingsDevices()) },
                goToBackups = { navController.navigate(Route.WalletBackups) },
            )
        }

        composable<Route.SettingsDevices> { entry ->
            SettingsDevicesScreen(
                viewModel = devices,
                afterMerge = entry.toRoute<Route.SettingsDevices>().afterMerge,
                onBack = { navController.navigateUp() },
                openReserve = { navController.navigate(Route.SystemTrx) },
            )
        }

        if (WalletSpace.current == WalletSpace.Primary) {
            composable<Route.WalletBackups> {
                WalletBackupScreen(
                    restoreOnly = false,
                    onBack = { navController.navigateUp() },
                    onSeed = { navController.navigate(Route.RecoverWalletFromWalletSystem) },
                    onRestored = { navController.popBackStack<Route.Wallet>(inclusive = false) },
                )
            }

            composable<Route.SettingsEmergency> {
                EmergencyScreen(goToBack = { navController.navigateUp() })
            }
        }

        composable<Route.SettingsAml> {
            SettingsAmlScreen(
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.SettingsPinChange> {
            LockScreen(
                toNavigate = {
                    navController.navigate(Route.SettingsPinCreate) {
                        // После проверки не возвращаемся на экран с уже подтверждённым PIN.
                        popUpTo<Route.SettingsPinChange> { inclusive = true }
                    }
                },
                goingBack = true,
                goToBack = { navController.navigateUp() },
            )
        }

        composable<Route.SettingsPinCreate> {
            CreateLockScreen(
                toNavigate = { navController.navigateUp() },
                goingBack = true,
                goToBack = { navController.navigateUp() },
            )
        }
    }
}

@Composable
private fun NavController.settingsViewModel(entry: NavBackStackEntry): SettingsViewModel {
    val graph = remember(entry) { getBackStackEntry<Route.SettingsGraph>() }
    return hiltViewModel(graph)
}
