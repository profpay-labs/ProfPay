package com.profpay.wallet.presentation.ui.feature.settings.emergency

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.SecureFlagPolicy
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.SettingsDivider
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.viewmodel.settings.EmergencyMode
import com.profpay.wallet.presentation.viewmodel.settings.EmergencyState
import com.profpay.wallet.presentation.viewmodel.settings.EmergencyStep
import kotlinx.coroutines.launch

internal enum class EmergencyPanel(
    val title: String,
    @param:DrawableRes val icon: Int,
    val button: String = title,
) {
    Help("Зачем нужен второй PIN", R.drawable.pp_smart_help, "Понятно"),
    Setup("Настроить второй PIN", R.drawable.pp_settings_lock),
    Resume("Вернуть второй вход", R.drawable.pp_key),
    Create("Второй кошелёк", R.drawable.pp_nav_wallet, "Как создать второй кошелёк"),
    Risk("Экстренное удаление", R.drawable.pp_delete),
    Verify("Проверка резервных копий", R.drawable.pp_shield, "Проверить резервные копии"),
    Reserve("Системный TRX", R.drawable.pp_settings_file, "Выбрать файл"),
    Confirm("Включить удаление?", R.drawable.pp_delete, "Включить удаление"),
    Disarm("Отключить удаление?", R.drawable.pp_shield, "Отключить удаление"),
    Disable("Отключить второй вход?", R.drawable.pp_settings_lock, "Отключить второй вход"),
}

internal val EmergencyMode.nextPanel: EmergencyPanel
    get() = when (this) {
        EmergencyMode.Unconfigured -> EmergencyPanel.Setup
        EmergencyMode.Paused -> EmergencyPanel.Resume
        EmergencyMode.NeedsWallet -> EmergencyPanel.Create
        EmergencyMode.Ready -> EmergencyPanel.Verify
        EmergencyMode.Armed -> EmergencyPanel.Disarm
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EmergencySheet(
    panel: EmergencyPanel,
    state: EmergencyState,
    mode: EmergencyMode,
    onOpen: (EmergencyPanel) -> Unit,
    onDismiss: () -> Unit,
    onAction: (EmergencyAction) -> Unit,
) {
    val busy by rememberUpdatedState(state.busy)
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !busy },
    )
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    fun close() {
        if (busy) return

        scope.launch {
            sheet.hide()
            if (!sheet.isVisible) onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheet,
        properties = ModalBottomSheetDefaults.properties(
            securePolicy = SecureFlagPolicy.SecureOn,
            shouldDismissOnBackPress = !state.busy,
        ),
        containerColor = colors.surface,
        scrimColor = Color(0x86071533),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        val root = LocalView.current.rootView
        DisposableEffect(root) {
            val previous = root.filterTouchesWhenObscured
            root.filterTouchesWhenObscured = true
            onDispose { root.filterTouchesWhenObscured = previous }
        }

        Column(Modifier.fillMaxWidth().navigationBarsPadding().animateContentSize(tween(240))) {
            key(panel) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(panel.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                        IconButton(onClick = ::close, enabled = !state.busy) {
                            Icon(painterResource(R.drawable.pp_close), "Закрыть", tint = colors.onSurfaceVariant)
                        }
                    }

                    PanelDetails(panel, mode)
                    if (state.step != EmergencyStep.Overview) EmergencyFeedback(state)

                    when (panel) {
                        EmergencyPanel.Help, EmergencyPanel.Create -> {
                            EmergencyButton("Понятно", R.drawable.pp_check, onClick = ::close)
                        }

                        EmergencyPanel.Risk -> {
                            val next = mode.nextPanel
                            EmergencyButton(next.button, next.icon) { onOpen(next) }
                        }

                        EmergencyPanel.Setup, EmergencyPanel.Resume -> EmergencyButton("Продолжить", panel.icon) {
                            onAction(EmergencyAction.Setup)
                        }

                        EmergencyPanel.Disable -> EmergencyButton("Подтвердить основным PIN", panel.icon) {
                            onAction(EmergencyAction.Disable)
                        }

                        EmergencyPanel.Disarm -> EmergencyButton("Подтвердить основным PIN", panel.icon) {
                            onAction(EmergencyAction.Disarm)
                        }

                        EmergencyPanel.Verify -> EmergencyButton("Начать проверку", panel.icon) { onAction(EmergencyAction.Verify) }

                        EmergencyPanel.Reserve -> EmergencyButton(panel.button, panel.icon, enabled = !state.busy) {
                            if (!busy) onAction(EmergencyAction.PickFile)
                        }

                        EmergencyPanel.Confirm -> EmergencyButton(panel.button, panel.icon, enabled = !state.busy, destructive = true) {
                            if (!busy) onAction(EmergencyAction.ConfirmRemoval)
                        }
                    }

                    if (panel != EmergencyPanel.Help && panel != EmergencyPanel.Create) {
                        TextButton(onClick = ::close, modifier = Modifier.fillMaxWidth(), enabled = !state.busy) {
                            val keep = panel == EmergencyPanel.Confirm || panel == EmergencyPanel.Verify
                            Text(if (keep) "Оставить только скрытие" else "Отмена", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

private const val RETAINED = "Ключи и кошельки второго профиля останутся на телефоне. История операций и данные на сервере сохранятся."
private const val RECOVERY = "Нужны seed-фразы всех основных кошельков и зашифрованная копия Системного TRX, если он создан."
private const val PAUSED = "Второй профиль и его ключи сохранятся. Чтобы вернуть доступ, понадобится прежний второй PIN."

@Composable
private fun PanelDetails(panel: EmergencyPanel, mode: EmergencyMode) {
    val colors = MaterialTheme.colorScheme

    when (panel) {
        EmergencyPanel.Help -> {
            Lead("Если вас попросят открыть приложение, второй PIN покажет отдельный профиль. Основные счета и операции в нём не видны.")
            PanelGroup {
                EmergencyRow(R.drawable.pp_nav_wallet, "Это настоящий кошелёк", "У него свои ключи. Сохраните его seed-фразу отдельно.")
                SettingsDivider()
                EmergencyRow(R.drawable.pp_hide, "Границы скрытия", "Записи о переводах в сети TRON остаются публичными.")
            }

            SecondPinChanges()
            if (mode == EmergencyMode.Armed) DeletionWarning() else EmergencyNote(PAUSED)
        }

        EmergencyPanel.Setup -> {
            Lead(
                "Подтвердите основной PIN и дважды введите новый код из четырёх цифр. " +
                    "Затем заблокируйте приложение и войдите по второму PIN, чтобы создать отдельный кошелёк.",
            )
            SecondPinChanges()
            EmergencyNote("Оба кода вводятся на одном экране. Удаление ключей включается отдельно.")
        }

        EmergencyPanel.Resume -> {
            Lead("Подтвердите основной PIN и введите прежний второй PIN. Вы снова сможете открывать второй профиль.")
            SecondPinChanges()
            EmergencyNote("Удаление ключей останется выключенным.")
        }

        EmergencyPanel.Create -> {
            Lead("Для второго профиля нужен отдельный кошелёк со своей seed-фразой.")
            PanelGroup {
                EmergencyRow(R.drawable.pp_settings_lock, "Войдите по второму PIN", "Заблокируйте приложение и введите второй PIN.")
                SettingsDivider()
                EmergencyRow(
                    R.drawable.pp_nav_wallet,
                    "Создайте кошелёк",
                    "Сохраните новую seed-фразу. Не используйте фразу основного кошелька.",
                )
                SettingsDivider()
                EmergencyRow(R.drawable.pp_swap, "Вернитесь в основной профиль", "Снова заблокируйте приложение и введите основной PIN.")
            }
            EmergencyNote("Если хотите только скрывать основные кошельки, на этом настройка закончена.")
        }

        EmergencyPanel.Risk -> {
            Lead(
                if (mode == EmergencyMode.Armed) {
                    "Переход из основного профиля по второму PIN запустит удаление без дополнительного подтверждения."
                } else {
                    "Если включить удаление, переход из основного профиля по второму PIN запустит его без дополнительного подтверждения."
                },
            )
            PanelGroup {
                EmergencyRow(
                    R.drawable.pp_delete,
                    "Что удалится",
                    "С телефона удалятся ключи всех основных кошельков и Системного TRX.",
                    colors.error,
                )
                SettingsDivider()
                EmergencyRow(R.drawable.pp_shield, "Что останется", RETAINED, colors.greenColor)
                SettingsDivider()
                EmergencyRow(R.drawable.pp_key, "Как вернуть доступ", RECOVERY)
            }
            EmergencyNote("Средства останутся в сети TRON. Без копий вы можете навсегда потерять доступ к ним.")
        }

        EmergencyPanel.Verify -> {
            Lead("Проверка проходит на телефоне. Она не включает удаление и не переводит деньги.")
            PanelGroup {
                EmergencyRow(R.drawable.pp_nav_wallet, "Основные кошельки", "Проверьте seed-фразу каждого кошелька по его адресу.")
                SettingsDivider()
                EmergencyRow(R.drawable.pp_settings_file, "Системный TRX", "Если он создан, понадобится зашифрованная копия текущего адреса.")
            }
            EmergencyNote("Храните файл и seed-фразы отдельно от телефона.")
        }

        EmergencyPanel.Reserve -> {
            Lead("Выберите зашифрованную копию текущего адреса Системного TRX. Файл проверяется только на устройстве.")
            EmergencyNote("Копию можно сохранить в разделе «Системный TRX».")
        }

        EmergencyPanel.Confirm -> {
            DeletionWarning()
            PanelGroup {
                EmergencyRow(R.drawable.pp_shield, "Что сохранится", RETAINED, colors.greenColor)
                SettingsDivider()
                EmergencyRow(R.drawable.pp_key, "Для восстановления", RECOVERY)
            }
            EmergencyNote(
                "Включение нужно подтвердить основным PIN. Второй PIN запустит удаление и при входе из уведомления. " +
                    "При изменении кошельков или ключа Системного TRX повторите проверку.",
            )
        }

        EmergencyPanel.Disarm -> {
            Lead("Подтвердите действие основным PIN. После этого второй PIN будет только открывать отдельный профиль.")
            EmergencyNote("Оба профиля и их ключи останутся на телефоне.")
        }

        EmergencyPanel.Disable -> {
            Lead(PAUSED)
            Lead("Уведомления снова покажут подробности. Для биометрии и автопроверки AML вернутся прежние настройки.")
            EmergencyNote("Потребуется основной PIN. Экстренное удаление отключится. Ключи обоих профилей останутся на телефоне.")
        }
    }
}

@Composable
private fun SecondPinChanges() {
    Text("При двух PIN", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)

    PanelGroup {
        EmergencyRow(R.drawable.pp_settings_finger, "Вход только по PIN", "Биометрия отключена в обоих профилях.")
        SettingsDivider()
        EmergencyRow(
            R.drawable.pp_settings_bell,
            "Уведомления без подробностей",
            "Вместо сумм и адресов вы увидите «Новое событие». Подробности откроются только по основному PIN. " +
                "Операции второго профиля не вызывают уведомлений.",
        )
        SettingsDivider()
        EmergencyRow(
            R.drawable.pp_settings_verified,
            "AML только вручную",
            "При поступлении денег проверка не запускается и плата за неё не списывается.",
        )
        SettingsDivider()
        EmergencyRow(
            R.drawable.pp_tap_cell,
            "Активация адресов",
            "Уведомление о пополнении Системного TRX не запускает автоматическую активацию сот.",
        )
    }

    EmergencyNote("Даже без подробностей уведомление может выдать активность. Его можно отключить в настройках Android.")
}

@Composable
private fun Lead(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, fontSize = 15.sp, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun PanelGroup(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background, RoundedCornerShape(20.dp)),
    ) {
        content()
    }
}

@Composable
internal fun EmergencyRow(
    @DrawableRes icon: Int,
    title: String,
    description: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)

    Row(
        Modifier.fillMaxWidth().then(action).padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(38.dp).background(tint.copy(.11f), RoundedCornerShape(13.dp)).padding(9.dp),
            tint = tint,
        )

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = styles.bodyLarge, fontSize = 15.sp, color = colors.onSurface)
            Text(description, style = styles.bodyMedium, fontSize = 13.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
        }

        if (onClick != null) {
            Icon(painterResource(R.drawable.pp_right), null, Modifier.size(17.dp), tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun EmergencyNote(text: String, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)

    Row(
        Modifier.fillMaxWidth().then(action).padding(horizontal = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(painterResource(R.drawable.pp_smart_help), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyMedium, fontSize = 13.sp, lineHeight = 18.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun DeletionWarning(onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.error.copy(.1f))
            .then(action)
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.pp_delete), null, Modifier.size(20.dp), colors.error)
            Text(
                if (onClick == null) "Удаление необратимо" else "Удаление включено",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.error,
            )
        }

        Text(
            "Переход по второму PIN удалит с телефона ключи основных кошельков и Системного TRX. " +
                "Без копий можно потерять доступ к деньгам.",
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = colors.onSurface,
        )

        if (onClick != null) {
            Text("Что останется и как вернуть доступ  ›", style = MaterialTheme.typography.bodySmall, color = colors.primary)
        }
    }
}
