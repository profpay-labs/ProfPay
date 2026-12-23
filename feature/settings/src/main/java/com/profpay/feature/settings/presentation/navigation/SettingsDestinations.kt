package com.profpay.feature.settings.presentation.navigation

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.profpay.core.common.WalletSpace
import com.profpay.feature.settings.presentation.account.SettingsAccountRoute
import com.profpay.feature.settings.presentation.aml.AutoAmlAvailability
import com.profpay.feature.settings.presentation.aml.SettingsAmlRoute
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.main.SettingsRoute
import com.profpay.feature.settings.presentation.main.SettingsViewModel
import com.profpay.feature.settings.presentation.notifications.SettingsNotificationsRoute
import com.profpay.feature.settings.presentation.security.BiometricSettingsViewModel
import com.profpay.feature.settings.presentation.security.SettingsSecurityRoute

class SettingsNotificationChannels(
    val eventsEnabled: @Composable () -> Boolean,
    val serviceVisible: (Context) -> Boolean,
    val serviceSettings: (Context) -> Intent,
)

fun NavGraphBuilder.settingsDestinations(
    navController: NavController,
    frame: @Composable () -> SettingsFrame,
    notificationChannels: SettingsNotificationChannels,
    isPrivate: (Context) -> Boolean,
    onOpenDevices: () -> Unit,
    onChangePin: () -> Unit,
    backupContent: @Composable (onBack: () -> Unit) -> Unit,
    emergencyContent: @Composable (onBack: () -> Unit) -> Unit,
) {
    composable<SettingsHome> { entry ->
        val biometrics by hiltViewModel<BiometricSettingsViewModel>().state.collectAsStateWithLifecycle()

        SettingsRoute(
            viewModel = navController.settingsViewModel(entry),
            frame = frame(),
            appNotifications = notificationChannels.eventsEnabled(),
            privateMode = isPrivate(LocalContext.current),
            biometric = biometrics.enabled && !biometrics.hidden,
            goToSettingsNotifications = {
                navController.navigate(SettingsNotifications)
            },
            goToSettingsSecurity = {
                navController.navigate(SettingsSecurity)
            },
            goToSettingsAccount = {
                navController.navigate(SettingsAccount)
            },
            goToSettingsAml = {
                navController.navigate(SettingsAml)
            },
        )
    }

    composable<SettingsAccount> {
        SettingsAccountRoute(
            frame = frame(),
            goToBack = { navController.navigateUp() },
        )
    }

    composable<SettingsNotifications> { entry ->
        val context = LocalContext.current

        SettingsNotificationsRoute(
            viewModel = navController.settingsViewModel(entry),
            frame = frame(),
            appEnabled = notificationChannels.eventsEnabled(),
            privateNotices = WalletSpace.current == WalletSpace.Primary && isPrivate(context),
            isServiceVisible = { notificationChannels.serviceVisible(context) },
            serviceSettings = { notificationChannels.serviceSettings(context) },
            goToBack = { navController.navigateUp() },
        )
    }

    composable<SettingsSecurity> {
        SettingsSecurityRoute(
            frame = frame(),
            privateMode = isPrivate(LocalContext.current),
            goToBack = { navController.navigateUp() },
            goToLock = onChangePin,
            goToEmergency = { navController.navigate(SettingsEmergency) },
            goToDevices = onOpenDevices,
            goToBackups = { navController.navigate(WalletBackups) },
        )
    }

    if (WalletSpace.current == WalletSpace.Primary) {
        composable<WalletBackups> {
            backupContent { navController.navigateUp() }
        }

        composable<SettingsEmergency> {
            emergencyContent { navController.navigateUp() }
        }
    }

    composable<SettingsAml> { entry ->
        val availability = when {
            !isPrivate(LocalContext.current) -> AutoAmlAvailability.AVAILABLE
            WalletSpace.current == WalletSpace.Secondary -> AutoAmlAvailability.HIDDEN_WALLET
            else -> AutoAmlAvailability.SECOND_PIN_ENABLED
        }

        SettingsAmlRoute(
            viewModel = navController.settingsViewModel(entry),
            availability = availability,
            frame = frame(),
            goToBack = { navController.navigateUp() },
        )
    }
}

@Composable
private fun NavController.settingsViewModel(entry: NavBackStackEntry): SettingsViewModel {
    val graph = remember(entry) {
        getBackStackEntry(checkNotNull(entry.destination.parent).id)
    }

    return hiltViewModel(graph)
}
