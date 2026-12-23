package com.profpay.wallet.presentation.navigation

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import com.profpay.core.ui.R as UiR
import com.profpay.wallet.R

enum class BottomBarTab(
    val title: String,
    @param:DrawableRes val iconRes: Int,
    @param:DrawableRes val selectedIconRes: Int,
) {
    SmartContracts(
        title = "Смарт",
        iconRes = R.drawable.pp_nav_smart,
        selectedIconRes = R.drawable.pp_nav_smart_filled,
    ),
    Profile(
        title = "Кошелёк",
        iconRes = UiR.drawable.pp_ui_nav_wallet,
        selectedIconRes = R.drawable.pp_nav_wallet_filled,
    ),
    Settings(
        title = "Настройки",
        iconRes = UiR.drawable.pp_ui_nav_settings,
        selectedIconRes = R.drawable.pp_nav_settings_filled,
    );

    @Composable
    fun icon(): ImageVector = ImageVector.vectorResource(id = iconRes)
}
