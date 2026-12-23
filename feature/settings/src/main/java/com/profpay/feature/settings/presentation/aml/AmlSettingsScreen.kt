package com.profpay.feature.settings.presentation.aml

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.SettingsGroup
import com.profpay.feature.settings.presentation.components.SettingsIntro
import com.profpay.feature.settings.presentation.components.SettingsLayout
import com.profpay.feature.settings.presentation.components.SettingsRow
import com.profpay.feature.settings.presentation.components.SettingsSwitch
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.core.ui.R as UiR

enum class AutoAmlAvailability { AVAILABLE, SECOND_PIN_ENABLED, HIDDEN_WALLET }

@Composable
fun AmlSettingsScreen(
    availability: AutoAmlAvailability,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    frame: SettingsFrame,
) {
    SettingsLayout(stringResource(R.string.settings_aml), frame, onBack = onBack) {
        SettingsIntro(
            icon = UiR.drawable.pp_ui_settings_verified,
            title = stringResource(R.string.settings_aml_income),
            subtitle = stringResource(R.string.settings_aml_description),
        )

        val note = when (availability) {
            AutoAmlAvailability.AVAILABLE -> stringResource(R.string.settings_aml_cost)
            AutoAmlAvailability.HIDDEN_WALLET -> stringResource(R.string.settings_aml_hidden)
            AutoAmlAvailability.SECOND_PIN_ENABLED ->
                stringResource(R.string.settings_aml_second_pin)
        }

        SettingsGroup(note = note) {
            if (availability != AutoAmlAvailability.AVAILABLE) {
                SettingsRow(
                    icon = UiR.drawable.pp_ui_settings_scan,
                    title = stringResource(R.string.settings_aml_income),
                    value = stringResource(R.string.settings_manual),
                )
            } else {
                SettingsSwitch(
                    icon = UiR.drawable.pp_ui_settings_scan,
                    title = stringResource(R.string.settings_aml_autocheck),
                    subtitle = stringResource(R.string.settings_aml_autocheck_description),
                    checked = enabled,
                    onChange = onEnabledChange,
                )
            }
        }

        SettingsGroup {
            Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(stringResource(R.string.settings_aml_where_report), style = MaterialTheme.typography.bodySmall)
                Text(
                    text = stringResource(R.string.settings_aml_report_description),
                    style = MaterialTheme.typography.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
