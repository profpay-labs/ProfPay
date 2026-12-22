package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.PrefKeys.AUTO_CHECK_AML
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.SettingsGroup
import com.profpay.wallet.presentation.ui.feature.settings.SettingsIntro
import com.profpay.wallet.presentation.ui.feature.settings.SettingsLayout
import com.profpay.wallet.presentation.ui.feature.settings.SettingsRow
import com.profpay.wallet.presentation.ui.feature.settings.SettingsSwitch
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.security.EmergencyPrivacy
import com.profpay.wallet.workers.AutomaticAmlHistory

@Composable
fun SettingsAmlScreen(goToBack: () -> Unit) {
    val preferences = sharedPref()
    val privateMode = EmergencyPrivacy.active(LocalContext.current)

    SettingsLayout("Проверка AML", onBack = goToBack) {
        SettingsIntro(
            icon = R.drawable.pp_settings_verified,
            title = "Проверка поступлений",
            subtitle = "Оценка риска и источники средств по входящим переводам.",
        )

        val note = when {
            !privateMode -> "Проверка платная. Стоимость списывается с центрального адреса в TRX."
            WalletSpace.current == WalletSpace.Secondary -> "Проверку можно заказать вручную в деталях перевода."
            else ->
                "Пока включён второй вход, проверку можно заказать только вручную. " +
                    "После отключения второго входа снова будет действовать ваш прежний выбор."
        }

        SettingsGroup(note = note) {
            if (privateMode) {
                SettingsRow(R.drawable.pp_settings_scan, "Проверка поступлений", "Вручную")
            } else {
                SettingsSwitch(
                    icon = R.drawable.pp_settings_scan,
                    title = "Автопроверка AML",
                    subtitle = "Для новых поступлений, даже без уведомления",
                    checked = preferences.booleanSetting(AUTO_CHECK_AML, true),
                ) { enabled ->
                    AutomaticAmlHistory.setEnabled(preferences, enabled)
                }
            }
        }

        SettingsGroup {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Где найти отчёт", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "Откройте входящий перевод в истории. В разделе AML доступны оценка риска, расшифровка и PDF.",
                    style = MaterialTheme.typography.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
