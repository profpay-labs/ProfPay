package com.profpay.wallet.presentation.ui.navigation

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.profpay.wallet.R

enum class BottomBarTab(
    val route: Route,
    val title: String,
    @param:DrawableRes val iconRes: Int,
    @param:DrawableRes val selectedIconRes: Int,
) {
    SmartContracts(
        route = Route.SmartContractList(),
        title = "Смарт",
        iconRes = R.drawable.pp_nav_smart,
        selectedIconRes = R.drawable.pp_nav_smart_filled,
    ),
    Profile(
        route = Route.Wallet,
        title = "Кошелёк",
        iconRes = R.drawable.pp_nav_wallet,
        selectedIconRes = R.drawable.pp_nav_wallet_filled,
    ),
    Settings(
        route = Route.SettingsGraph,
        title = "Настройки",
        iconRes = R.drawable.pp_nav_settings,
        selectedIconRes = R.drawable.pp_nav_settings_filled,
    );

    @Composable
    fun icon(): ImageVector = ImageVector.vectorResource(id = iconRes)
}
