package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.BackupFolderIllustration
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DriveRestoreIllustration
import com.profpay.wallet.presentation.ui.feature.settings.SecurityShortcutCard
import com.profpay.wallet.presentation.ui.feature.settings.accentShortcut
import com.profpay.wallet.presentation.ui.feature.settings.softShortcut
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.settings.BackupState

private enum class DriveSheet { Management, Protection }

private enum class AutoBackupStatus(
    val label: String,
) {
    Inactive("Не настроено"),
    Active("Включено"),
    Paused("На паузе"),
}

@Composable
internal fun DriveBackupContent(
    state: BackupState,
    onSave: () -> Unit,
    onRestore: () -> Unit,
    onConfigure: () -> Unit,
    onDisable: () -> Unit,
    onHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var sheet by remember { mutableStateOf<DriveSheet?>(null) }
    val enabled = !state.busy
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (compactBackupLayout) 12.dp else 16.dp),
    ) {
        DriveActions(enabled, onSave, onRestore)

        Column(Modifier.fillMaxWidth().securitySurface()) {
            AutomaticBackups(state) {
                if (state.autoEnabled) sheet = DriveSheet.Management else onConfigure()
            }

            HorizontalDivider(Modifier.padding(horizontal = 15.dp), color = colors.outline.copy(alpha = 0.19f))
            BackupRow(R.drawable.pp_history, "История версий", "До трёх автокопий", enabled = enabled, onClick = onHistory)
        }

        DriveProtectionNotice { sheet = DriveSheet.Protection }
    }

    when (sheet) {
        DriveSheet.Management -> DeviceAccessSheet("Автокопирование", onDismiss = { sheet = null }) {
            if (state.paused) {
                Text("Проверьте подключение к интернету и доступ ProfPay ко всем трём файлам на Google Диске.")
            }

            Text(
                "После отключения ProfPay перестанет обновлять три файла на Диске. Существующие копии останутся доступны.",
                color = colors.onSurfaceVariant,
            )

            BackupAction("Отключить автокопирование", enabled, danger = true) {
                sheet = null
                onDisable()
            }
        }

        DriveSheet.Protection -> DeviceAccessSheet("Защита копий", onDismiss = { sheet = null }) {
            Text("ProfPay шифрует файл на телефоне. Google получает только зашифрованную копию.")
            Text(
                "Для восстановления понадобятся файл .ppwallet и пароль от него. Храните их отдельно. " +
                    "Чтобы удалить файл из облака, откройте Google Drive.",
                color = colors.onSurfaceVariant,
            )

            BackupAction("Понятно", enabled = true) { sheet = null }
        }

        null -> Unit
    }
}

@Composable
private fun DriveActions(enabled: Boolean, onSave: () -> Unit, onRestore: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = maxWidth / LocalDensity.current.fontScale < 292.dp

        @Composable
        fun Cards(card: Modifier) {
            SecurityShortcutCard(
                title = "Сохранить",
                description = if (inline) "Выбрать кошельки и задать пароль" else "Выбрать кошельки\nи задать пароль",
                colors = colors.accentShortcut,
                inline = inline,
                modifier = card.securityButton(onSave, enabled = enabled),
                compactTitle = true,
            ) { BackupFolderIllustration(it) }

            SecurityShortcutCard(
                title = "Восстановить",
                description = if (inline) "Открыть файл .ppwallet с Диска" else "Открыть файл\n.ppwallet с Диска",
                colors = colors.softShortcut,
                inline = inline,
                modifier = card.securityButton(onRestore, enabled = enabled),
                compactTitle = true,
            ) { DriveRestoreIllustration(it) }
        }

        if (inline) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Cards(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (maxWidth < 320.dp) 9.dp else 12.dp),
            ) {
                Cards(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AutomaticBackups(state: BackupState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = when {
        state.paused -> AutoBackupStatus.Paused
        state.autoEnabled -> AutoBackupStatus.Active
        else -> AutoBackupStatus.Inactive
    }

    val action = when {
        !state.autoEnabled -> "Настроить"
        state.paused -> "Проверить настройки"
        else -> "Управлять"
    }
    val description = if (state.paused) {
        "Копии не обновляются. Проверьте доступ к трём файлам на Диске."
    } else {
        "Копии обновляются при изменениях в выбранных кошельках, пока ProfPay открыт и разблокирован."
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !state.busy, role = Role.Button, onClickLabel = action, onClick = onClick)
            .animateContentSize(tween(220))
            .padding(start = 15.dp, end = 15.dp, top = 16.dp),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Автокопирование",
                modifier = Modifier.padding(end = 6.dp),
                color = colors.onSurface,
                style = MaterialTheme.typography.compactAction,
                letterSpacing = (-0.4).sp,
            )

            AnimatedContent(status, label = "Статус автокопирования") { current ->
                val tint = when (current) {
                    AutoBackupStatus.Paused -> if (colors.isGraphite) Color(0xFFFFAE79) else Color(0xFFA54C07)
                    AutoBackupStatus.Active -> colors.primary
                    AutoBackupStatus.Inactive -> colors.onSurfaceVariant
                }

                Text(
                    current.label,
                    modifier = Modifier.background(tint.copy(alpha = 0.11f), CircleShape).padding(9.dp, 4.dp),
                    color = tint,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        Text(
            text = description,
            modifier = Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.detail,
            color = colors.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.heightIn(min = 46.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                action,
                modifier = Modifier.weight(1f, fill = false),
                color = colors.primary,
                style = MaterialTheme.typography.labelLarge,
            )
            Icon(painterResource(R.drawable.pp_forward), null, Modifier.size(17.dp), tint = colors.primary)
        }
    }
}

@Composable
private fun DriveProtectionNotice(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .securityButton(onClick, radius = 17.dp)
            .padding(12.dp, 13.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackupWarningIcon()

        Text(
            "Если удалить ключи с телефона, зашифрованные копии останутся на Диске.",
            modifier = Modifier.weight(1f),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.detail,
        )

        Icon(painterResource(R.drawable.pp_right), null, Modifier.size(15.dp), tint = colors.outline)
    }
}
