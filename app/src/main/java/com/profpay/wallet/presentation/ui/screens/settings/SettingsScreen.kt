package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.wallet.PrefKeys.AUTO_CHECK_AML
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.feature.settings.DocumentRow
import com.profpay.wallet.presentation.ui.feature.settings.SettingsDivider
import com.profpay.wallet.presentation.ui.feature.settings.SettingsGroup
import com.profpay.wallet.presentation.ui.feature.settings.SettingsLayout
import com.profpay.wallet.presentation.ui.feature.settings.SettingsRow
import com.profpay.wallet.presentation.ui.feature.settings.ThemeSelector
import com.profpay.wallet.presentation.ui.shared.getTextValueTheme
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.settings.ProfileState
import com.profpay.wallet.presentation.viewmodel.settings.SettingsAccountViewModel
import com.profpay.wallet.presentation.viewmodel.settings.SettingsEvent
import com.profpay.wallet.presentation.viewmodel.settings.SettingsViewModel
import com.profpay.wallet.presentation.viewmodel.settings.ThemeState
import com.profpay.wallet.presentation.viewmodel.settings.ThemeViewModel
import com.profpay.wallet.security.EmergencyPrivacy

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    themeViewModel: ThemeViewModel = hiltViewModel(),
    account: SettingsAccountViewModel = hiltViewModel(),
    goToSettingsNotifications: () -> Unit,
    goToSettingsAccount: () -> Unit,
    goToSettingsSecurity: () -> Unit,
    goToSettingsAml: () -> Unit,
) {
    val theme by themeViewModel.state.collectAsStateWithLifecycle()
    val state by account.state.collectAsStateWithLifecycle()
    val telegram by viewModel.telegramEnabled.collectAsStateWithLifecycle()

    WithSettingsMessages(viewModel) {
        SettingsContent(
            currentTheme = (theme as? ThemeState.Success)?.themeStateResult ?: ThemeViewModel.THEME_SYSTEM,
            onThemeSelected = themeViewModel::setTheme,
            onAccount = goToSettingsAccount,
            onAml = goToSettingsAml,
            onNotifications = goToSettingsNotifications,
            onSecurity = goToSettingsSecurity,
            profileState = state,
            appNotifications = notificationsAllowed(),
            telegramNotifications = telegram,
        )
    }
}

@Composable
internal fun WithSettingsMessages(viewModel: SettingsViewModel, content: @Composable (WalletMessages) -> Unit) {
    val messages = rememberWalletMessages()
    val owner = LocalLifecycleOwner.current

    LaunchedEffect(owner, viewModel) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.events.collect { event ->
                when (event) {
                    is SettingsEvent.ShowError -> messages.signal("Настройки", event.message, transient = true)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        content(messages)
        WalletMessageHost(messages, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun SettingsContent(
    currentTheme: Int,
    onThemeSelected: (Int) -> Unit,
    onAccount: () -> Unit,
    onAml: () -> Unit,
    onNotifications: () -> Unit,
    onSecurity: () -> Unit,
    profileState: ProfileState,
    appNotifications: Boolean,
    telegramNotifications: Boolean,
) {
    var choosingTheme by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val preferences = sharedPref()
    val privateMode = EmergencyPrivacy.active(LocalContext.current)
    val autoAml = !privateMode && preferences.booleanSetting(AUTO_CHECK_AML, true)
    val biometric = !privateMode &&
        !preferences.booleanSetting(BIOMETRY_HIDDEN, false) &&
        preferences.booleanSetting(BIOMETRIC_LOGIN, true)
    val telegram = telegramNotifications && (profileState as? ProfileState.Ready)?.profile?.linked == true

    val channels = when {
        appNotifications && telegram -> "Два канала"
        appNotifications -> "В приложении"
        telegram -> "Telegram"
        else -> "Выключены"
    }
    val themeIcon = when (currentTheme) {
        ThemeViewModel.THEME_DARK -> R.drawable.pp_settings_moon
        ThemeViewModel.THEME_LIGHT -> R.drawable.pp_settings_sun
        else -> R.drawable.pp_settings_half
    }

    SettingsLayout("Настройки", profile = { ProfileHeader(profileState, onAccount) }) {
        SettingsGroup("Кошелёк") {
            SettingsRow(
                icon = R.drawable.pp_settings_verified,
                title = "Безопасность",
                value = if (biometric) "Биометрия" else "PIN-код",
                onClick = onSecurity,
            )
            SettingsDivider()
            SettingsRow(
                icon = R.drawable.pp_settings_scan,
                title = "Проверка AML",
                value = if (autoAml) "Авто" else "Вручную",
                tint = colors.greenColor,
                active = autoAml,
                onClick = onAml,
            )
            SettingsDivider()
            SettingsRow(
                icon = R.drawable.pp_settings_bell,
                title = "Уведомления",
                value = channels,
                tint = if (colors.isGraphite) Color(0xFFCAB2FF) else Color(0xFF7746C6),
                onClick = onNotifications,
            )
        }

        SettingsGroup("Оформление") {
            SettingsRow(themeIcon, "Тема", getTextValueTheme(currentTheme)) { choosingTheme = true }
            SettingsDivider()
            SettingsRow(R.drawable.pp_settings_currency, "Валюта", "USD")
        }

        SettingsGroup("Помощь и документы") {
            DocumentRow(R.drawable.pp_settings_help, "Поддержка")
            SettingsDivider()
            DocumentRow(R.drawable.pp_settings_faq, "FAQ")
            SettingsDivider()
            DocumentRow(R.drawable.pp_settings_file, "Политика конфиденциальности")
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
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Открыть аккаунт", onClick = onClick)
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
            Icon(painterResource(R.drawable.pp_person), null, Modifier.size(25.dp), tint = foreground)

            if (profile?.linked == true) {
                Icon(
                    painterResource(R.drawable.pp_settings_telegram),
                    contentDescription = "Telegram привязан",
                    modifier = Modifier.align(Alignment.BottomEnd).size(18.dp)
                        .background(Color(0xFF199FED), CircleShape).padding(3.dp),
                    tint = Color.White,
                )
            }
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = profile?.title ?: "Аккаунт ProfPay",
                style = MaterialTheme.typography.titleMedium,
                fontSize = 19.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val subtitle = when (state) {
                ProfileState.Loading -> "Загрузка профиля…"
                ProfileState.Unavailable -> "Профиль недоступен"
                is ProfileState.Ready -> "UNID ${state.profile.userId}"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                color = Color.White.copy(alpha = 0.88f),
            )
        }

        Icon(painterResource(R.drawable.pp_right), null, Modifier.size(19.dp), tint = Color.White)
    }
}
