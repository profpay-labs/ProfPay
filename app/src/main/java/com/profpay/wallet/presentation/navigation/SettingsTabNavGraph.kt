package com.profpay.wallet.presentation.navigation

import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.feature.auth.presentation.navigation.openPinChange
import com.profpay.feature.auth.presentation.navigation.pinChangeDestinations
import com.profpay.feature.onboarding.presentation.navigation.openWalletRecovery
import com.profpay.feature.settings.presentation.navigation.SettingsHome
import com.profpay.feature.settings.presentation.navigation.SettingsNotificationChannels
import com.profpay.feature.settings.presentation.navigation.settingsDestinations
import com.profpay.feature.settings.presentation.security.devices.SettingsDevicesRoute
import com.profpay.feature.settings.presentation.security.devices.WalletDevicesViewModel
import com.profpay.feature.wallet.presentation.navigation.SystemTrx
import com.profpay.wallet.notification.NotificationUtils
import com.profpay.wallet.notification.notificationsAllowed

internal fun NavGraphBuilder.settingsTabNavGraph(
    navController: NavController,
    devices: () -> WalletDevicesViewModel,
) {
    navigation<Route.SettingsGraph>(startDestination = SettingsHome) {
        settingsDestinations(
            navController = navController,
            frame = { settingsFrame() },
            notificationChannels = notificationChannels,
            isPrivate = EmergencyPrivacy::active,
            onOpenDevices = { navController.navigate(Route.SettingsDevices()) },
            onChangePin = navController::openPinChange,
            backupContent = { onBack ->
                WalletBackupDestination(
                    restoreOnly = false,
                    onBack = onBack,
                    onSeed = navController::openWalletRecovery,
                    onRestored = { navController.popBackStack<Route.Wallet>(inclusive = false) },
                )
            },
            emergencyContent = { onBack -> EmergencyDestination(onBack) },
        )

        composable<Route.SettingsDevices> { entry ->
            val context = LocalContext.current

            SettingsDevicesRoute(
                viewModel = devices(),
                frame = settingsFrame(),
                securityNotificationsEnabled = { NotificationUtils.securityEnabled(context) },
                securityNotificationSettings = { NotificationUtils.securitySettings(context) },
                afterMerge = entry.toRoute<Route.SettingsDevices>().afterMerge,
                onBack = { navController.navigateUp() },
                openReserve = { navController.navigate(SystemTrx) },
            )
        }

        pinChangeDestinations(navController, frame = { pinScreenFrame() })
    }
}

private val notificationChannels = SettingsNotificationChannels(
    eventsEnabled = { notificationsAllowed() },
    serviceVisible = NotificationUtils::serviceVisible,
    serviceSettings = NotificationUtils::serviceSettings,
)
