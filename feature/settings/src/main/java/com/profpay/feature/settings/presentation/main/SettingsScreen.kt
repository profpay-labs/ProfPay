package com.profpay.feature.settings.presentation.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.DocumentRow
import com.profpay.feature.settings.presentation.components.SettingsDivider
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.SettingsGroup
import com.profpay.feature.settings.presentation.components.SettingsLayout
import com.profpay.feature.settings.presentation.components.SettingsRow
import com.profpay.feature.settings.presentation.model.ProfileState
import com.profpay.feature.settings.presentation.model.SettingsTheme
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
fun SettingsScreen(
    currentTheme: SettingsTheme?,
    onThemeSelected: (SettingsTheme) -> Unit,
    onAccount: () -> Unit,
    onAml: () -> Unit,
    onNotifications: () -> Unit,
    onSecurity: () -> Unit,
    profileState: ProfileState,
    appNotifications: Boolean,
    telegramNotifications: Boolean,
    autoAml: Boolean,
    biometric: Boolean,
    frame: SettingsFrame,
) {
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val telegram = telegramNotifications && (profileState as? ProfileState.Ready)?.profile?.linked == true

    val channels = when {
        appNotifications && telegram -> stringResource(R.string.settings_channels_both)
        appNotifications -> stringResource(R.string.settings_channels_app)
        telegram -> stringResource(R.string.settings_telegram)
        else -> stringResource(R.string.settings_channels_off)
    }
    val themeIcon = when (currentTheme) {
        SettingsTheme.DARK -> R.drawable.pp_settings_moon
        SettingsTheme.LIGHT -> R.drawable.pp_settings_sun
        else -> R.drawable.pp_settings_half
    }

    SettingsLayout(stringResource(R.string.settings_title), frame, profile = { ProfileHeader(profileState, onAccount) }) {
        SettingsGroup(stringResource(R.string.settings_wallet)) {
            SettingsRow(
                icon = UiR.drawable.pp_ui_settings_verified,
                title = stringResource(R.string.settings_security),
                value = if (biometric) stringResource(R.string.settings_biometry) else stringResource(R.string.settings_pin),
                onClick = onSecurity,
            )
            SettingsDivider()
            SettingsRow(
                icon = UiR.drawable.pp_ui_settings_scan,
                title = stringResource(R.string.settings_aml),
                value = if (autoAml) stringResource(R.string.settings_automatic) else stringResource(R.string.settings_manual),
                tint = colors.greenColor,
                active = autoAml,
                onClick = onAml,
            )
            SettingsDivider()
            SettingsRow(
                icon = UiR.drawable.pp_ui_settings_bell,
                title = stringResource(R.string.settings_notifications),
                value = channels,
                tint = if (colors.isGraphite) Color(0xFFCAB2FF) else Color(0xFF7746C6),
                onClick = onNotifications,
            )
        }

        SettingsGroup(stringResource(R.string.settings_appearance)) {
            SettingsRow(
                icon = themeIcon,
                title = stringResource(R.string.settings_theme),
                value = currentTheme?.let { stringResource(it.label) }.orEmpty(),
            ) { choosingTheme = true }
            SettingsDivider()
            SettingsRow(R.drawable.pp_settings_currency, stringResource(R.string.settings_currency), "USD")
        }

        SettingsGroup(stringResource(R.string.settings_help_and_documents)) {
            DocumentRow(R.drawable.pp_settings_help, stringResource(R.string.settings_support))
            SettingsDivider()
            DocumentRow(R.drawable.pp_settings_faq, stringResource(R.string.settings_faq))
            SettingsDivider()
            DocumentRow(UiR.drawable.pp_ui_settings_file, stringResource(R.string.settings_privacy_policy))
        }
    }

    if (choosingTheme) {
        ThemeSelector(
            current = currentTheme,
            onDismiss = { choosingTheme = false },
            onSelected = {
                choosingTheme = false
                onThemeSelected(it)
            },
        )
    }
}

@Composable
private fun ProfileHeader(state: ProfileState, onClick: () -> Unit) {
    val profile = (state as? ProfileState.Ready)?.profile
    val colors = MaterialTheme.colorScheme
    val foreground = if (colors.isGraphite) colors.primary else Color.White

    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.settings_open_account), onClick = onClick)
            .padding(start = 20.dp, end = 18.dp, top = 7.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(52.dp)
                .background(foreground.copy(alpha = 0.13f), CircleShape)
                .border(1.dp, foreground.copy(alpha = 0.32f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_person), null, Modifier.size(25.dp), tint = foreground)

            if (profile?.linked == true) {
                Icon(
                    painterResource(R.drawable.pp_settings_telegram),
                    contentDescription = stringResource(R.string.settings_telegram_linked),
                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp)
                        .background(Color(0xFF199FED), CircleShape).padding(3.dp),
                    tint = Color.White,
                )
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = profile?.handle ?: stringResource(R.string.settings_account_default),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            val subtitle = when (state) {
                ProfileState.Loading -> stringResource(R.string.settings_profile_loading)
                ProfileState.Unavailable -> stringResource(R.string.settings_profile_unavailable)
                is ProfileState.Ready -> stringResource(R.string.settings_profile_unid, state.profile.userId.toString())
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.detail,
                color = Color.White.copy(alpha = 0.88f),
            )
        }

        Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(19.dp), tint = Color.White)
    }
}
