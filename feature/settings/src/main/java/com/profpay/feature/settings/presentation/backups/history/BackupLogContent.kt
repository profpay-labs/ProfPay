package com.profpay.feature.settings.presentation.backups.history

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.domain.user.model.BackupLogin
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupPrimaryAction
import com.profpay.feature.settings.presentation.backups.components.BackupWarningIcon
import com.profpay.feature.settings.presentation.backups.components.backupSummaryBackground
import com.profpay.feature.settings.presentation.backups.components.compactBackupLayout
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.security.components.BackupFolderIllustration
import com.profpay.feature.settings.presentation.security.components.accentShortcut
import com.profpay.feature.settings.presentation.security.components.securityButton
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.feature.settings.presentation.security.components.settingsNavigationPadding
import com.profpay.feature.settings.presentation.security.devices.components.deviceTimeLabel
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.inlineAction
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.time.LocalDate
import java.time.ZoneId
import com.profpay.core.ui.R as UiR

@Composable
fun BackupLogContent(
    state: BackupUiState,
    onRefresh: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    // При сбое обновления оставляем известные входы, но не выдаём пустой кэш за актуальную историю.
    val entries = state.history?.logins?.takeUnless { it.isEmpty() && state.error != null }
    var sheet by remember(entries) { mutableStateOf<BackupLogSheet?>(null) }

    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
        AnimatedContent(
            targetState = entries,
            modifier = modifier.fillMaxWidth(),
            transitionSpec = {
                (fadeIn(tween(190)) + slideInVertically(tween(230)) { it / 22 }) togetherWith fadeOut(tween(110))
            },
            label = "Журнал входов по копии",
        ) { logins ->
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val history = remember(logins, zone) { BackupLoginHistory(logins.orEmpty(), zone) }
            val latest = history.latest
            val dayPadding = if (compactBackupLayout) 2.dp else 7.dp

            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(top = 9.dp, bottom = 22.dp),
            ) {
                if (latest == null) {
                    item {
                        BackupLogPlaceholder(
                            available = logins != null,
                            error = state.error,
                            busy = state.busy,
                            onRefresh = onRefresh,
                        )
                    }
                } else {
                    if (state.error != null) {
                        item {
                            DeviceNote(stringResource(R.string.backup_log_stale, state.error), warning = true)
                            Spacer(Modifier.size(12.dp))
                        }
                    }

                    item {
                        LatestBackupLogin(latest) { sheet = BackupLogSheet.Entry(latest) }
                        PreviousLoginsHeader(history.previousByDay.isNotEmpty(), state.busy, onRefresh)
                    }

                    history.previousByDay.forEach { (day, events) ->
                        item(contentType = "day") {
                            Text(
                                text = day.backupDayLabel(today),
                                modifier = Modifier
                                    .padding(start = 4.dp, top = dayPadding, bottom = 4.dp)
                                    .semantics { heading() },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium,
                                style = MaterialTheme.typography.detail,
                            )
                        }

                        itemsIndexed(events, contentType = { _, _ -> "login" }) { index, login ->
                            PreviousBackupLogin(
                                login = login,
                                time = history.time(login),
                                first = index == 0,
                                last = index == events.lastIndex,
                                onClick = { sheet = BackupLogSheet.Entry(login) },
                            )
                        }
                    }
                }

                item {
                    BackupLogProtection(hasEntries = latest != null) {
                        sheet = if (latest == null) BackupLogSheet.Protection else BackupLogSheet.Unrecognized
                    }
                    Spacer(Modifier.settingsNavigationPadding(bottomPadding))
                }
            }
        }
    }

    sheet?.let { current ->
        BackupLogDetails(
            sheet = current,
            onDismiss = { sheet = null },
            onUnrecognized = { sheet = BackupLogSheet.Unrecognized },
        )
    }
}

@Composable
private fun BackupLogPlaceholder(available: Boolean, error: String?, busy: Boolean, onRefresh: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val compact = compactBackupLayout
    val loading = busy && !available
    val title = when {
        loading -> stringResource(R.string.backup_log_loading)
        available -> stringResource(R.string.backup_log_empty)
        else -> stringResource(R.string.backup_log_failed)
    }
    val message = when {
        loading -> null
        available -> stringResource(R.string.backup_log_empty_hint)
        else -> error ?: stringResource(R.string.backup_log_retry_hint)
    }

    Column(
        modifier = Modifier.fillMaxWidth().securitySurface(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (available || loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (compact) 155.dp else 188.dp)
                    .backupSummaryBackground(colors.isGraphite),
                contentAlignment = Alignment.Center,
            ) {
                BackupFolderIllustration(Modifier.width(if (compact) 128.dp else 153.dp), showClock = true)
            }
        } else {
            val tint = if (colors.isGraphite) Color(0xFFFFAE79) else Color(0xFFC45216)
            val background = if (colors.isGraphite) Color(0xFF412F24) else Color(0xFFFFF0E6)

            Icon(
                painterResource(UiR.drawable.pp_ui_offline),
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .padding(top = 24.dp, bottom = 8.dp)
                    .size(66.dp)
                    .background(background, RoundedCornerShape(23.dp))
                    .padding(17.dp),
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp, if (compact) 16.dp else 21.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = colors.onSurface,
            )

            if (message != null) {
                Text(
                    message,
                    modifier = Modifier.padding(top = 8.dp, bottom = 19.dp),
                    style = MaterialTheme.typography.detail,
                    textAlign = TextAlign.Center,
                    color = colors.onSurfaceVariant,
                )
                BackupPrimaryAction(
                    if (available) stringResource(R.string.backup_log_refresh) else stringResource(R.string.backup_log_retry),
                    !busy,
                    onRefresh,
                ) {
                    Icon(painterResource(UiR.drawable.pp_ui_sync), null, Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun LatestBackupLogin(login: BackupLogin, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.accentShortcut
    val compact = compactBackupLayout
    val largeText = LocalDensity.current.fontScale > 1.2f
    val timestamp = login.at.deviceTimeLabel()
    val address = login.ipAddress

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .securityButton(onClick, radius = 23.dp)
            .backupSummaryBackground(colors.isGraphite)
            .heightIn(min = if (compact) 132.dp else 153.dp)
            .padding(start = 17.dp, end = 10.dp, top = 15.dp, bottom = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(painterResource(UiR.drawable.pp_ui_clock), null, Modifier.size(15.dp), tint = accent.detail)
                Text(
                    stringResource(R.string.backup_log_latest),
                    color = accent.detail,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                )
            }

            Text(
                login.deviceName(),
                modifier = Modifier.padding(top = 9.dp, bottom = 3.dp),
                color = accent.title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (address == null) timestamp else "$timestamp · $address",
                color = accent.detail,
                style = MaterialTheme.typography.labelSmall,
            )

            Row(
                modifier = Modifier.padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(painterResource(UiR.drawable.pp_ui_settings_file), null, Modifier.size(15.dp), tint = accent.title)
                Text(login.copyLabel(), color = accent.title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
            }
        }

        BackupFolderIllustration(Modifier.width(if (largeText) 69.dp else 93.dp), showClock = true)
    }
}

@Composable
private fun PreviousLoginsHeader(hasPrevious: Boolean, busy: Boolean, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 3.dp, top = if (compactBackupLayout) 0.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (hasPrevious) stringResource(R.string.backup_log_previous) else stringResource(R.string.backup_log_no_previous),
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.compactAction,
        )

        TextButton(onClick = onRefresh, enabled = !busy, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Icon(painterResource(UiR.drawable.pp_ui_sync), null, Modifier.size(17.dp))
            Text(
                stringResource(R.string.backup_log_refresh),
                modifier = Modifier.padding(start = 6.dp),
                style = MaterialTheme.typography.inlineAction,
            )
        }
    }
}

@Composable
private fun PreviousBackupLogin(
    login: BackupLogin,
    time: String,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val connector = colors.primary.copy(alpha = 0.29f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp)
            .drawBehind {
                val x = 18.5.dp.toPx()
                val gap = 23.dp.toPx()

                if (!first) drawLine(connector, Offset(x, 0f), Offset(x, center.y - gap), 1.dp.toPx())
                if (!last) drawLine(connector, Offset(x, center.y + gap), Offset(x, size.height), 1.dp.toPx())
            }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            painterResource(UiR.drawable.pp_ui_settings_phone),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier
                .size(37.dp)
                .background(colors.primary.copy(alpha = 0.1f), CircleShape)
                .padding(8.dp),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .securityButton(onClick, radius = 17.dp)
                .padding(horizontal = 14.dp, vertical = if (compactBackupLayout) 10.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    login.deviceName(),
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                    color = colors.onSurface,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(time, color = colors.primary, style = MaterialTheme.typography.labelMedium)
            }

            login.ipAddress?.let { ip ->
                Text(
                    stringResource(R.string.backup_log_ip_address, ip),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Text(login.copyLabel(), color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BackupLogProtection(hasEntries: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val title = if (hasEntries) stringResource(R.string.backup_log_unrecognized) else stringResource(R.string.backup_protection)
    val hint = if (hasEntries) {
        stringResource(R.string.backup_log_unrecognized_hint)
    } else {
        stringResource(R.string.backup_log_storage_hint)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compactBackupLayout) 10.dp else 13.dp)
            .securityButton(onClick)
            .heightIn(min = 66.dp)
            .padding(14.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (hasEntries) {
            BackupWarningIcon()
        } else {
            Icon(
                painterResource(UiR.drawable.pp_ui_security_emergency),
                contentDescription = null,
                modifier = Modifier
                    .size(37.dp)
                    .background(colors.primary.copy(alpha = 0.1f), RoundedCornerShape(13.dp))
                    .padding(8.dp),
                tint = colors.primary,
            )
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = colors.onSurface, style = MaterialTheme.typography.bodySmall)
            Text(hint, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }

        Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(15.dp), tint = colors.outline)
    }
}
