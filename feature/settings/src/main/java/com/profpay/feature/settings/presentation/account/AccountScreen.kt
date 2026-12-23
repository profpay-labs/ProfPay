package com.profpay.feature.settings.presentation.account

import android.content.ClipData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.SettingsGroup
import com.profpay.feature.settings.presentation.components.SettingsIntro
import com.profpay.feature.settings.presentation.components.SettingsLayout
import com.profpay.feature.settings.presentation.model.ProfileState
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import kotlinx.coroutines.launch
import com.profpay.core.ui.R as UiR

@Composable
fun AccountScreen(
    state: ProfileState,
    onBack: () -> Unit,
    frame: SettingsFrame,
    onLink: (String) -> Unit,
    messages: WalletMessages = rememberWalletMessages(),
) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val onCopy: (String, String) -> Unit = { label, value ->
        scope.launch {
            messages.copy(clipboard, ClipData.newPlainText(label, value), "Скопировано")
        }
    }

    SettingsLayout(stringResource(R.string.settings_account), frame, onBack = onBack) {
        if (state !is ProfileState.Ready) {
            SettingsIntro(
                icon = UiR.drawable.pp_ui_person,
                title = stringResource(R.string.settings_account_default),
                subtitle = stringResource(
                    if (state == ProfileState.Loading) R.string.settings_profile_loading
                    else R.string.settings_profile_unavailable,
                ),
            )
            return@SettingsLayout
        }

        val profile = state.profile
        SettingsIntro(
            icon = UiR.drawable.pp_ui_person,
            title = profile.handle ?: stringResource(R.string.settings_account_default),
            subtitle = stringResource(
                if (profile.linked) R.string.settings_telegram_linked else R.string.settings_telegram_unlinked,
            ),
        )

        SettingsGroup("ProfPay") {
            AccountField(onCopy, "UNID", profile.userId.toString())
            HorizontalDivider(Modifier.padding(horizontal = 15.dp))

            val appId = profile.appId
            val shortId = if (appId.length > 12) "${appId.take(6)}…${appId.takeLast(6)}" else appId
            AccountField(onCopy, "APP ID", appId, display = shortId)
            HorizontalDivider(Modifier.padding(horizontal = 15.dp))

            AccountField(onCopy, stringResource(R.string.settings_account_status), "User")
        }

        SettingsGroup(stringResource(R.string.settings_telegram)) {
            if (profile.linked) {
                AccountField(onCopy, stringResource(R.string.settings_telegram_username), profile.handle)
                HorizontalDivider(Modifier.padding(horizontal = 15.dp))
                val telegramId = profile.telegramId.toString()
                val groupedId = telegramId
                    .reversed()
                    .chunked(3)
                    .joinToString(" ")
                    .reversed()
                AccountField(onCopy, "Telegram ID", telegramId, display = groupedId)
            } else {
                TelegramLinkCard { onLink(profile.appId) }
            }
        }
    }
}

@Composable
private fun AccountField(
    onCopy: (String, String) -> Unit,
    label: String,
    value: String?,
    display: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val copy = if (value == null) Modifier else {
        Modifier.clickable(onClickLabel = stringResource(R.string.settings_copy_label, label)) {
            onCopy(label, value)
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
                text = display ?: value ?: stringResource(R.string.settings_not_specified),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface,
            )
        }

        if (value != null) {
            Icon(painterResource(UiR.drawable.pp_ui_copy), null, Modifier.size(17.dp), tint = colors.primary)
        }
    }
}

@Composable
private fun TelegramLinkCard(onLink: () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(R.string.settings_telegram_link_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
            onClick = onLink,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(painterResource(R.drawable.pp_settings_telegram), null, Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(stringResource(R.string.settings_telegram_link), style = MaterialTheme.typography.labelLarge)
        }
    }
}
