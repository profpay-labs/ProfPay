package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.WithWalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.settings.SettingsGroup
import com.profpay.wallet.presentation.ui.feature.settings.SettingsIntro
import com.profpay.wallet.presentation.ui.feature.settings.SettingsLayout
import com.profpay.wallet.presentation.ui.widgets.SettingsBotWidget
import com.profpay.wallet.presentation.ui.widgets.openSettingsBot
import com.profpay.wallet.presentation.viewmodel.settings.ProfileState
import com.profpay.wallet.presentation.viewmodel.settings.SettingsAccountViewModel
import kotlinx.coroutines.launch

@Composable
fun SettingsAccountScreen(
    goToBack: () -> Unit,
    viewModel: SettingsAccountViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    val issue = LocalConnection.current.issue
    LifecycleResumeEffect(issue) {
        if (issue == null) viewModel.refreshTelegram()
        onPauseOrDispose { }
    }

    WithWalletMessages { messages ->
        AccountContent(state, goToBack, messages) { context.openSettingsBot(it, messages) }
    }
}

@Composable
internal fun AccountContent(
    state: ProfileState,
    onBack: () -> Unit,
    messages: WalletMessages = rememberWalletMessages(),
    onLink: (String) -> Unit,
) {
    SettingsLayout("Аккаунт", onBack = onBack) {
        if (state !is ProfileState.Ready) {
            SettingsIntro(
                icon = R.drawable.pp_person,
                title = "Аккаунт ProfPay",
                subtitle = if (state == ProfileState.Loading) "Загрузка профиля…" else "Профиль недоступен",
            )
            return@SettingsLayout
        }

        val profile = state.profile
        SettingsIntro(
            icon = R.drawable.pp_person,
            title = profile.title,
            subtitle = if (profile.linked) "Telegram привязан" else "Telegram не привязан",
        )

        SettingsGroup("ProfPay") {
            AccountField(messages, "UNID", profile.userId.toString())
            HorizontalDivider(Modifier.padding(horizontal = 15.dp))

            val appId = profile.appId
            val shortId = if (appId.length > 12) "${appId.take(6)}…${appId.takeLast(6)}" else appId
            AccountField(messages, "APP ID", appId, display = shortId)
            HorizontalDivider(Modifier.padding(horizontal = 15.dp))

            AccountField(messages, "Статус", "User")
        }

        SettingsGroup("Telegram") {
            if (profile.linked) {
                AccountField(messages, "Имя пользователя", profile.handle)
                HorizontalDivider(Modifier.padding(horizontal = 15.dp))
                val telegramId = profile.telegramId.toString()
                val groupedId = telegramId
                    .reversed()
                    .chunked(3)
                    .joinToString(" ")
                    .reversed()
                AccountField(messages, "Telegram ID", telegramId, display = groupedId)
            } else {
                SettingsBotWidget { onLink(profile.appId) }
            }
        }
    }
}

@Composable
private fun AccountField(
    messages: WalletMessages,
    label: String,
    value: String?,
    display: String = value ?: "Не указано",
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val copy = if (value == null) Modifier else {
        Modifier.clickable(onClickLabel = "Скопировать $label") {
            scope.launch {
                messages.copy(clipboard, ClipData.newPlainText(label, value), "Скопировано")
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(copy)
            .heightIn(min = 50.dp)
            .padding(horizontal = 15.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(end = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Text(
                text = display,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface,
            )
        }

        if (value != null) {
            Icon(painterResource(R.drawable.pp_copy), null, Modifier.size(17.dp), tint = colors.primary)
        }
    }
}
