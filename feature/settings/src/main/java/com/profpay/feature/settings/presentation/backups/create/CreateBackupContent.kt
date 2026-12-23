package com.profpay.feature.settings.presentation.backups.create

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupPrimaryAction
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.components.BackupRowLabel
import com.profpay.feature.settings.presentation.backups.components.BackupWarningIcon
import com.profpay.feature.settings.presentation.backups.components.addressCount
import com.profpay.feature.settings.presentation.backups.components.backupSummaryBackground
import com.profpay.feature.settings.presentation.backups.components.compactBackupLayout
import com.profpay.feature.settings.presentation.backups.components.walletCount
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.security.components.BackupFolderIllustration
import com.profpay.feature.settings.presentation.security.components.accentShortcut
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.inlineAction
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
fun CreateBackupContent(
    state: BackupUiState,
    onToggle: (String) -> Unit,
    onToggleAll: () -> Unit,
    onDestination: (Boolean) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = compactBackupLayout
    val enabled = !state.busy && !state.waiting
    val gap = if (compact) 6.dp else 13.dp

    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
        Column(modifier.fillMaxWidth()) {
            BackupSummary(state)

            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(start = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                BackupHeading(stringResource(R.string.backup_create_selection))
                TextButton(
                    onClick = onToggleAll,
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 4.dp),
                ) {
                    Text(
                        if (state.allSelected) stringResource(R.string.backup_create_select_none) else stringResource(R.string.backup_create_select_all),
                        style = MaterialTheme.typography.inlineAction,
                    )
                }
            }

            BackupSelection(state, enabled, onToggle)
            BackupHeading(
                if (state.automatic) stringResource(R.string.backup_drive_auto) else stringResource(R.string.backup_create_destination),
                Modifier.padding(start = 3.dp, top = if (compact) 10.dp else 16.dp, bottom = if (compact) 6.dp else 10.dp),
            )

            if (state.automatic) {
                Column(Modifier.fillMaxWidth().securitySurface()) {
                    BackupRow(
                        R.drawable.pp_drive,
                        stringResource(R.string.backup_page_drive),
                        stringResource(R.string.backup_create_automatic_hint),
                    )
                }
            } else {
                BackupDestinations(state.drive, enabled, onDestination)
            }

            PasswordNotice(Modifier.padding(vertical = gap))
            BackupPrimaryAction(
                title = if (state.selected.isNotEmpty()) stringResource(R.string.backup_create_continue) else stringResource(R.string.backup_create_wallet_required),
                enabled = enabled && state.selected.isNotEmpty(),
                onClick = onContinue,
            )
        }
    }
}

@Composable
private fun BackupSummary(state: BackupUiState) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.accentShortcut
    val compact = compactBackupLayout
    val dark = colors.isGraphite

    val title = if (state.selected.isEmpty()) stringResource(R.string.backup_create_no_wallets) else walletCount(state.selected.size)
    val detail = when {
        state.selected.isEmpty() -> stringResource(R.string.backup_create_wallet_required_hint)
        state.reserve != null && state.includeReserve -> addressCount(state.selectedAddressCount) + stringResource(R.string.backup_reserve_suffix)
        else -> addressCount(state.selectedAddressCount)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 82.dp else 103.dp)
            .clip(RoundedCornerShape(23.dp))
            .backupSummaryBackground(dark)
            .padding(start = 16.dp, end = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.backup_create_summary),
                color = accent.detail,
                style = MaterialTheme.typography.labelSmall,
            )

            AnimatedContent(
                targetState = title to detail,
                transitionSpec = { fadeIn(tween(160, 60)) togetherWith fadeOut(tween(100)) },
                label = stringResource(R.string.backup_page_review),
            ) { (wallets, addresses) ->
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(wallets, color = accent.title, style = MaterialTheme.typography.titleLarge)
                    Text(addresses, color = accent.detail, style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        BackupFolderIllustration(Modifier.width(if (compact) 78.dp else 90.dp))
    }
}

@Composable
private fun BackupHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.semantics { heading() },
        color = MaterialTheme.colorScheme.onBackground,
        style = MaterialTheme.typography.compactAction,
    )
}

@Composable
private fun BackupSelection(state: BackupUiState, enabled: Boolean, onToggle: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth().securitySurface()) {
        state.items.forEachIndexed { index, item ->
            val hint = item.address.take(6) + "…" + item.address.takeLast(4)
            val count = addressCount(item.addressCount).replace(' ', '\u00A0')

            BackupCheckbox(
                icon = UiR.drawable.pp_ui_wallet,
                title = item.name,
                detail = "$hint · $count",
                checked = item.address in state.selected,
                enabled = enabled,
                onToggle = { onToggle(item.address) },
            )

            if (index < state.items.lastIndex || state.reserve != null) {
                HorizontalDivider(Modifier.padding(start = 62.dp, end = 16.dp), color = colors.outline.copy(alpha = 0.19f))
            }
        }

        state.reserve?.let { address ->
            BackupCheckbox(
                icon = UiR.drawable.pp_ui_vault,
                title = stringResource(R.string.backup_reserve),
                detail = stringResource(R.string.backup_reserve_key),
                checked = state.includeReserve,
                enabled = enabled,
                onToggle = { onToggle(address) },
            )
        }
    }
}

@Composable
private fun BackupCheckbox(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, enabled = enabled, role = Role.Checkbox) { onToggle() }
            .heightIn(min = if (compactBackupLayout) 52.dp else 62.dp)
            .padding(13.dp, 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackupRowLabel(icon, title, detail)
        BackupCheckmark(checked)
    }
}

@Composable
private fun BackupCheckmark(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    val fill by animateColorAsState(if (checked) colors.primary else colors.surface, tween(170), label = "Фон флажка")
    val stroke by animateColorAsState(if (checked) colors.primary else colors.outline, tween(170), label = "Рамка флажка")
    val progress = animateFloatAsState(if (checked) 1f else 0f, tween(160), label = "Выбор кошелька")

    Icon(
        imageVector = Icons.Default.Check,
        contentDescription = null,
        tint = colors.onPrimary,
        modifier = Modifier
            .size(21.dp)
            .background(fill, shape)
            .border(1.5.dp, stroke, shape)
            .padding(3.dp)
            .graphicsLayer {
                alpha = progress.value
                scaleX = progress.value
                scaleY = progress.value
            },
    )
}

@Composable
private fun BackupDestinations(drive: Boolean, enabled: Boolean, onDestination: (Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val stack = this.maxWidth / LocalDensity.current.fontScale < 290.dp

        @Composable
        fun Options(modifier: Modifier) {
            DestinationCard(false, !drive, enabled, modifier) { onDestination(false) }
            DestinationCard(true, drive, enabled, modifier) { onDestination(true) }
        }

        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Options(Modifier.fillMaxWidth()) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Options(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun DestinationCard(drive: Boolean, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val radius = 16.dp
    val tint by animateColorAsState(if (selected) colors.primary else colors.onSurface, tween(180), label = "Название хранилища")
    val border by animateColorAsState(if (selected) colors.primary else Color.Transparent, tween(180), label = "Контур хранилища")
    val fill by animateColorAsState(
        if (selected) colors.primary.copy(alpha = if (colors.isGraphite) 0.13f else 0.09f) else Color.Transparent,
        tween(180),
        label = "Фон хранилища",
    )

    Row(
        modifier = modifier
            .securitySurface(radius)
            .background(fill)
            .border(1.5.dp, border, RoundedCornerShape(radius))
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = if (compactBackupLayout) 50.dp else 57.dp)
            .padding(5.dp, 8.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (drive) {
            Image(painterResource(R.drawable.pp_drive), null, Modifier.size(19.dp))
        } else {
            Icon(painterResource(UiR.drawable.pp_ui_settings_file), null, Modifier.size(19.dp), tint = colors.primary)
        }

        Text(
            text = if (drive) stringResource(R.string.backup_page_drive) else stringResource(R.string.backup_create_file),
            modifier = Modifier.weight(1f, fill = false),
            color = tint,
            style = MaterialTheme.typography.inlineAction,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PasswordNotice(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    var showDetails by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.backup_protection),
            ) { showDetails = true }
            .heightIn(min = 48.dp)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackupWarningIcon()
        Text(
            stringResource(R.string.backup_create_protection_hint),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }

    if (showDetails) {
        DeviceAccessSheet(stringResource(R.string.backup_protection), onDismiss = { showDetails = false }) {
            Text(stringResource(R.string.backup_create_protection_file))
            Text(stringResource(R.string.backup_create_protection_storage), color = colors.onSurfaceVariant)

            BackupAction(stringResource(R.string.backup_understood), enabled = true) { showDetails = false }
        }
    }
}
