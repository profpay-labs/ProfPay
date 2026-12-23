package com.profpay.feature.settings.presentation.navigation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Старые имена сериализации сохраняют ID экранов в сохраненном стеке вкладки.
private const val LEGACY_ROUTE = "com.profpay.wallet.presentation.ui.navigation.Route."

@Serializable
@SerialName(LEGACY_ROUTE + "Settings")
data object SettingsHome

@Serializable
@SerialName(LEGACY_ROUTE + "WalletBackups")
data object WalletBackups

@Serializable
@SerialName(LEGACY_ROUTE + "SettingsNotifications")
data object SettingsNotifications

@Serializable
@SerialName(LEGACY_ROUTE + "SettingsSecurity")
data object SettingsSecurity

@Serializable
@SerialName(LEGACY_ROUTE + "SettingsAccount")
data object SettingsAccount

@Serializable
@SerialName(LEGACY_ROUTE + "SettingsAml")
data object SettingsAml

@Serializable
@SerialName(LEGACY_ROUTE + "SettingsEmergency")
internal data object SettingsEmergency
