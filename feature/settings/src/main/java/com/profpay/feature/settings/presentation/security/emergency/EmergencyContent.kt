package com.profpay.feature.settings.presentation.security.emergency

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.navigation.BackTitleBar
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.SettingsDivider
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.components.SettingsGroup
import com.profpay.feature.settings.presentation.security.components.settingsNavigationPadding
import com.profpay.wallet.presentation.ui.components.custom.swipeGradient
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.paragraph
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.core.ui.R as UiR

enum class EmergencyAction { Setup, Disable, Verify, Disarm, PickFile, ConfirmRemoval, Retry }

@Composable
fun EmergencyContent(
    state: EmergencyUiState,
    onBack: () -> Unit,
    frame: SettingsFrame,
    onAction: (EmergencyAction) -> Unit,
) {
    // Только иллюстрация. Переключение вкладок не передаёт PIN и не меняет активный профиль.
    var second by rememberSaveable { mutableStateOf(true) }
    var details by remember(state.mode, state.step) { mutableStateOf<EmergencyPanel?>(null) }
    val mode = state.mode

    Column(Modifier.fillMaxSize().walletBackdrop(headerHeight = 350.dp)) {
        Box(Modifier.fillMaxWidth().statusBarsPadding()) {
            BackTitleBar(
                title = stringResource(R.string.security_emergency),
                onBack = { if (!state.busy) onBack() },
                hasConnectionIssue = frame.hasConnectionIssue,
                connectionIndicator = { frame.connectionIndicator(it, true) },
            )

            if (!frame.hasConnectionIssue) {
                IconButton(
                    onClick = { details = EmergencyPanel.Help },
                    modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
                    enabled = !state.busy && mode != null,
                ) {
                    Icon(
                        painterResource(UiR.drawable.pp_ui_smart_help),
                        stringResource(R.string.security_emergency_help),
                        Modifier.size(32.dp).background(Color.White.copy(.12f), CircleShape).padding(6.dp),
                        Color.White,
                    )
                }
            }
        }

        frame.notice()

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val viewport = this.maxHeight
            val compact = viewport < 665.dp
            val colors = MaterialTheme.colorScheme
            val gap = if (compact) 10.dp else 14.dp

            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport)) {
                LoginPreview(second, compact) { second = it }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.background, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .padding(horizontal = 16.dp, vertical = if (compact) 12.dp else 18.dp),
                    verticalArrangement = Arrangement.spacedBy(gap),
                ) {
                    if (mode != null) {
                        LoginExplanation(mode, second) { if (!state.busy) details = it }
                    }

                    if (state.step == EmergencyStep.Overview) {
                        EmergencyFeedback(state)
                    }
                }

                Spacer(Modifier.weight(1f).fillMaxWidth().background(colors.background))

                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .settingsNavigationPadding(frame.bottomPadding)
                        .padding(start = 16.dp, end = 16.dp, bottom = if (compact) 4.dp else 10.dp),
                ) {
                    EmergencyOverviewActions(
                        mode = mode,
                        busy = state.busy,
                        onOpen = { details = it },
                        onRetry = { onAction(EmergencyAction.Retry) },
                    )
                }
            }
        }
    }

    val panel = when (state.step) {
        EmergencyStep.Reserve -> EmergencyPanel.Reserve
        EmergencyStep.Confirm -> EmergencyPanel.Confirm
        else -> details
    }

    if (mode != null && panel != null) {
        EmergencySheet(
            panel = panel,
            state = state,
            mode = mode,
            onOpen = { details = it },
            onDismiss = {
                if (state.step == EmergencyStep.Overview) details = null else onBack()
            },
            onAction = {
                details = null
                onAction(it)
            },
        )
    }
}

@Composable
private fun EmergencyOverviewActions(
    mode: EmergencyMode?,
    busy: Boolean,
    onOpen: (EmergencyPanel) -> Unit,
    onRetry: () -> Unit,
) {
    if (mode != null) {
        val panel = mode.nextPanel
        EmergencyButton(panel.button, panel.icon, enabled = !busy) { onOpen(panel) }

        if (mode.enabled) {
            TextButton(
                onClick = { onOpen(EmergencyPanel.Disable) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.security_disable_second_pin), style = MaterialTheme.typography.labelLarge)
            }
        }
    } else if (!busy) {
        EmergencyButton(stringResource(R.string.security_retry), UiR.drawable.pp_ui_refresh) {
            onRetry()
        }
    }
}

@Composable
private fun LoginExplanation(mode: EmergencyMode, second: Boolean, onOpen: (EmergencyPanel) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    val armed = mode == EmergencyMode.Armed
    val status = when (mode) {
        EmergencyMode.Unconfigured -> stringResource(R.string.security_second_pin_unconfigured)
        EmergencyMode.Paused -> stringResource(R.string.security_second_pin_paused)
        EmergencyMode.NeedsWallet -> stringResource(R.string.security_second_pin_configured)
        EmergencyMode.Ready, EmergencyMode.Armed -> stringResource(R.string.security_second_pin_active)
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Что вы увидите", style = styles.sectionTitle, color = colors.onBackground)
        val tint = if (mode.enabled) colors.greenColor else colors.onSurfaceVariant

        Row(
            Modifier.background(tint.copy(.1f), CircleShape).padding(horizontal = 9.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(6.dp).background(tint, CircleShape))
            Text(status, style = styles.labelMedium, color = tint)
        }
    }

    AnimatedContent(
        targetState = second,
        transitionSpec = { fadeIn(tween(190, 80)) togetherWith fadeOut(tween(120)) },
        modifier = Modifier.padding(horizontal = 3.dp),
        label = "Описание входа",
    ) { previewSecond ->
        Text(
            text = when {
                armed && previewSecond -> "Второй профиль и его ключи сохранятся."
                armed -> "Основные кошельки видны только здесь."
                previewSecond -> "Основные кошельки скрыты. Смена профиля не переводит деньги между адресами."
                else -> "Вы видите свои кошельки и историю. Здесь можно настроить второй вход или отключить его."
            },
            style = styles.paragraph,
            color = colors.onBackground,
        )
    }

    if (armed) {
        DeletionWarning(onClick = { onOpen(EmergencyPanel.Risk) })
        EmergencyNote("Что отключено при двух PIN") { onOpen(EmergencyPanel.Help) }
        return
    }

    SettingsGroup {
        EmergencyRow(
            UiR.drawable.pp_ui_settings_bell,
            if (mode.enabled) "Как работают два PIN" else "Что изменится",
            "Только PIN, скрытые детали уведомлений, AML и активация сот вручную.",
            onClick = { onOpen(EmergencyPanel.Help) },
        )
        SettingsDivider()
        EmergencyRow(
            UiR.drawable.pp_ui_delete,
            "Удаление ключей",
            "Выключено. Второй PIN только переключает профили.",
            tint = colors.error,
            onClick = { onOpen(EmergencyPanel.Risk) },
        )
    }

    when (mode) {
        EmergencyMode.Paused -> EmergencyNote("Данные второго профиля сохранены. Чтобы вернуться, нужен прежний второй PIN.")
        EmergencyMode.NeedsWallet -> EmergencyNote("Войдите по второму PIN, создайте кошелёк и вернитесь по основному PIN.")
        else -> Unit
    }
}

@Composable
internal fun EmergencyFeedback(state: EmergencyUiState) {
    val message = if (state.busy) stringResource(R.string.security_verifying) else state.message ?: return

    Text(
        message,
        modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun EmergencyButton(
    title: String,
    @DrawableRes icon: Int,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        !enabled -> Modifier.background(colors.surfaceVariant)
        destructive -> Modifier.background(colors.error)
        else -> Modifier.background(swipeGradient())
    }
    val textColor = when {
        !enabled -> colors.onSurfaceVariant
        destructive -> colors.onError
        else -> colors.onPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), textColor)
        Text(title, style = MaterialTheme.typography.compactAction, color = textColor, textAlign = TextAlign.Center)
    }
}
