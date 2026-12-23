package com.profpay.feature.settings.presentation.backups.drive

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.components.BackupWarningIcon
import com.profpay.feature.settings.presentation.backups.components.compactBackupLayout
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.security.components.BackupFolderIllustration
import com.profpay.feature.settings.presentation.security.components.SecurityShortcutCard
import com.profpay.feature.settings.presentation.security.components.accentShortcut
import com.profpay.feature.settings.presentation.security.components.securityButton
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.feature.settings.presentation.security.components.softShortcut
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

private enum class DriveSheet { Management, Protection }

private enum class AutoBackupStatus(
    @param:StringRes val label: Int,
) {
    Inactive(R.string.backup_drive_auto_inactive),
    Active(R.string.backup_drive_auto_active),
    Paused(R.string.backup_drive_auto_paused),
}

@Composable
fun DriveBackupContent(
    state: BackupUiState,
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
            BackupRow(
                UiR.drawable.pp_ui_history,
                stringResource(R.string.backup_drive_history),
                stringResource(R.string.backup_drive_history_hint),
                enabled = enabled,
                onClick = onHistory,
            )
        }

        DriveProtectionNotice { sheet = DriveSheet.Protection }
    }

    when (sheet) {
        DriveSheet.Management -> DeviceAccessSheet(stringResource(R.string.backup_drive_auto), onDismiss = { sheet = null }) {
            if (state.paused) {
                Text(stringResource(R.string.backup_drive_auto_access))
            }

            Text(
                stringResource(R.string.backup_drive_auto_disable_hint),
                color = colors.onSurfaceVariant,
            )

            BackupAction(stringResource(R.string.backup_drive_auto_disable), enabled, danger = true) {
                sheet = null
                onDisable()
            }
        }

        DriveSheet.Protection -> DeviceAccessSheet(stringResource(R.string.backup_drive_protection), onDismiss = { sheet = null }) {
            Text(stringResource(R.string.backup_drive_protection_encryption))
            Text(
                stringResource(R.string.backup_drive_protection_delete),
                color = colors.onSurfaceVariant,
            )

            BackupAction(stringResource(R.string.backup_understood), enabled = true) { sheet = null }
        }

        null -> Unit
    }
}

@Composable
private fun DriveActions(enabled: Boolean, onSave: () -> Unit, onRestore: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val inline = this.maxWidth / LocalDensity.current.fontScale < 292.dp

        @Composable
        fun Cards(card: Modifier) {
            SecurityShortcutCard(
                title = stringResource(R.string.backup_drive_save),
                description = if (inline) stringResource(R.string.backup_drive_save_inline) else stringResource(R.string.backup_drive_save_stacked),
                colors = colors.accentShortcut,
                inline = inline,
                modifier = card.securityButton(onSave, enabled = enabled),
                compactTitle = true,
            ) { BackupFolderIllustration(it) }

            SecurityShortcutCard(
                title = stringResource(R.string.backup_restore),
                description = if (inline) stringResource(R.string.backup_drive_restore_inline) else stringResource(R.string.backup_drive_restore_stacked),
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
                horizontalArrangement = Arrangement.spacedBy(if (this.maxWidth < 320.dp) 9.dp else 12.dp),
            ) {
                Cards(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AutomaticBackups(state: BackupUiState, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val status = when {
        state.paused -> AutoBackupStatus.Paused
        state.autoEnabled -> AutoBackupStatus.Active
        else -> AutoBackupStatus.Inactive
    }

    val action = when {
        !state.autoEnabled -> stringResource(R.string.backup_drive_configure)
        state.paused -> stringResource(R.string.backup_drive_check_settings)
        else -> stringResource(R.string.backup_drive_manage)
    }
    val description = if (state.paused) {
        stringResource(R.string.backup_drive_files_unavailable)
    } else {
        stringResource(R.string.backup_drive_files_refresh)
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
                stringResource(R.string.backup_drive_auto),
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
                    stringResource(current.label),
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
            Icon(painterResource(UiR.drawable.pp_ui_forward), null, Modifier.size(17.dp), tint = colors.primary)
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
            stringResource(R.string.backup_drive_phone_removal_hint),
            modifier = Modifier.weight(1f),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.detail,
        )

        Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(15.dp), tint = colors.outline)
    }
}
