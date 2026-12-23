package com.profpay.feature.settings.presentation.security.devices

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.security.components.SecurityLayout
import com.profpay.feature.settings.presentation.security.components.securityButton
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.feature.settings.presentation.security.devices.components.AccessRow
import com.profpay.feature.settings.presentation.security.devices.components.DeviceDivider
import com.profpay.feature.settings.presentation.security.devices.components.DeviceGroup
import com.profpay.feature.settings.presentation.security.devices.components.DeviceHelpSheet
import com.profpay.feature.settings.presentation.security.devices.components.DeviceInformationSheet
import com.profpay.feature.settings.presentation.security.devices.components.DeviceMapArt
import com.profpay.feature.settings.presentation.security.devices.components.DeviceRow
import com.profpay.feature.settings.presentation.security.devices.components.LoginAlertSheet
import com.profpay.feature.settings.presentation.security.devices.components.ProfileProtection
import com.profpay.feature.settings.presentation.security.devices.components.devicePlace
import com.profpay.feature.settings.presentation.security.devices.components.deviceTimeLabel
import com.profpay.feature.settings.presentation.security.devices.components.key
import com.profpay.feature.settings.presentation.security.devices.components.localTime
import com.profpay.feature.settings.presentation.security.devices.components.shortWallet
import com.profpay.feature.settings.presentation.security.devices.requests.DeviceRequestDialog
import com.profpay.feature.settings.presentation.security.devices.requests.RecoveryFileSheet
import com.profpay.wallet.presentation.ui.theme.inlineAction
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import com.profpay.core.ui.R as UiR

@Composable
fun DevicesScreen(
    status: DeviceStatus?,
    busy: Boolean,
    error: Boolean,
    frame: SettingsFrame,
    sessionKey: Any? = null,
    securityEnabled: Boolean,
    showSystemSettings: Boolean,
    onBack: () -> Unit,
    refresh: (String?) -> Unit,
    openSettings: () -> Unit,
    openReserve: () -> Unit,
    saveRecoveryFile: (() -> Unit)? = null,
    decideDevice: (PendingProfileDevice, Boolean) -> Unit = { _, _ -> },
    afterMerge: Boolean = false,
) {
    val shortScreen = LocalConfiguration.current.screenHeightDp < 730
    var selected by rememberSaveable(sessionKey, status?.wallet) { mutableStateOf<String?>(null) }
    var checkBackup by rememberSaveable { mutableStateOf(afterMerge) }

    // За время импорта на другом устройстве уже могли создать файл.
    LaunchedEffect(status?.wallet, status?.protection, busy, error) {
        if (!checkBackup || status == null || busy || error) return@LaunchedEffect
        if (!status.protection.enabled) return@LaunchedEffect

        checkBackup = false
        if (!status.protection.hasRecoveryFile && selected == null) selected = "backupAfterMerge"
    }

    SecurityLayout(
        frame = frame,
        header = { DevicesHeader(status?.wallet, busy, onBack, refresh = { refresh(null) }, frame = frame) },
        sectionSpacing = if (shortScreen) 15.dp else 21.dp,
    ) { compact, available ->
        if (error) {
            Column(Modifier.fillMaxWidth().securitySurface()) {
                val note = stringResource(
                    if (status == null) R.string.security_devices_load_failed else R.string.security_devices_cached,
                )
                AccessRow(stringResource(R.string.security_retry), UiR.drawable.pp_ui_refresh, note) { refresh(null) }
            }
        }

        if (status != null) {
            key(status.wallet) {
                DeviceOverview(status, compact, available < 250.dp) { selected = it }
            }
        }

        ProfileProtection(
            status = status.takeIf { saveRecoveryFile != null },
            securityEnabled = securityEnabled,
            showSystemSettings = showSystemSettings,
            onFile = { selected = "file" },
            onHelp = { selected = "help" },
            openSettings = openSettings,
            openReserve = openReserve,
        )

        val previous = status?.previousDevices.orEmpty()
        if (previous.isNotEmpty()) {
            DeviceGroup(stringResource(R.string.security_previous_installs), count = previous.size) {
                previous.forEachIndexed { index, device ->
                    if (index > 0) DeviceDivider()

                    val subtitle = "Нет доступа · ${device.lastSeen.localTime()}"
                    AccessRow(device.model ?: stringResource(R.string.security_android_device), UiR.drawable.pp_ui_clock, subtitle) {
                        selected = device.key
                    }
                }
            }
        }
    }

    val selection = selected ?: return
    val close = { selected = null }

    if (selection == "help") {
        DeviceHelpSheet(close, openReserve)
        return
    }

    // В состоянии экрана остаётся только идентификатор. Решение всегда относится к актуальному запросу.
    if (status == null) return

    val request = status.pendingDevices.singleOrNull { it.key == selection }
    val alert = status.alerts.singleOrNull { it.key == selection }
    val device = status.devices.firstOrNull { it.key == selection }
    val previous = status.previousDevices.firstOrNull { it.key == selection }
    val backupOffer = selection == "backupAfterMerge" && !status.protection.hasRecoveryFile

    key(selection, request, status.protection.hasRecoveryFile) {
        when {
            request != null -> DeviceRequestDialog(request, status.protection, busy, close) { approve ->
                close()
                decideDevice(request, approve)
            }

            alert != null -> LoginAlertSheet(alert, busy, close) {
                close()
                refresh(alert.id)
            }

            device != null -> DeviceInformationSheet(device, close)

            previous != null -> DeviceInformationSheet(previous, close, previous = true)

            (selection == "file" || backupOffer) && saveRecoveryFile != null -> {
                RecoveryFileSheet(status.protection, busy, close, afterMerge = backupOffer) {
                    close()
                    saveRecoveryFile()
                }
            }
        }
    }
}

@Composable
private fun DevicesHeader(
    wallet: String?,
    busy: Boolean,
    onBack: () -> Unit,
    refresh: () -> Unit,
    frame: SettingsFrame,
) {
    val colors = MaterialTheme.colorScheme

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(painterResource(UiR.drawable.pp_ui_back), stringResource(R.string.security_back), tint = colors.onBackground)
            }

            Column(
                modifier = Modifier.weight(1f).padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    stringResource(R.string.security_active_devices),
                    style = MaterialTheme.typography.sectionTitle,
                    textAlign = TextAlign.Center,
                    color = colors.onBackground,
                )

                if (wallet != null) {
                    Text(
                        "Кошелёк · ${wallet.shortWallet()}",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            if (!frame.hasConnectionIssue) {
                IconButton(onClick = refresh, enabled = !busy) {
                    Icon(
                        painterResource(UiR.drawable.pp_ui_refresh),
                        stringResource(R.string.security_refresh_devices),
                        Modifier.size(21.dp),
                        tint = colors.onBackground,
                    )
                }
            } else {
                frame.connectionIndicator(Modifier.width(48.dp), true)
            }
        }

        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

private data class Highlight(
    val key: String,
    val title: String,
    val model: String?,
    val location: String,
    val ip: String?,
    val time: Long,
    val action: String,
)

private fun DeviceStatus.highlights() = buildList {
    for (request in pendingDevices) {
        val merge = request.mergeToken != null
        add(
            Highlight(
                request.key, if (merge) "Объединение профилей" else "Запрос на вход",
                request.model, devicePlace(request.city, request.country), request.ip, request.createdAt,
                if (merge) "Проверить запрос" else "Проверить вход",
            ),
        )
    }

    for (alert in alerts) {
        add(
            Highlight(
                alert.key, "Новый вход", alert.model, devicePlace(alert.city, alert.country),
                alert.ip, alert.at, "Проверить вход",
            ),
        )
    }
}

@Composable
private fun DeviceOverview(status: DeviceStatus, compact: Boolean, largeText: Boolean, select: (String) -> Unit) {
    val current = status.devices.firstOrNull { it.current } ?: return
    val events = remember(status) { status.highlights() }
    val highlight = events.firstOrNull() ?: Highlight(
        current.key, "Этот телефон", current.model, devicePlace(current.city, current.country),
        current.ip, current.loginAt ?: current.linkedAt, "Подробнее",
    )
    val displayed = if (events.isEmpty()) {
        status.devices.filterNot { it.current }
    } else {
        status.devices.sortedByDescending { it.current }
    }

    key(highlight.key) {
        HighlightCard(highlight, events.isNotEmpty(), compact, largeText) { select(highlight.key) }
    }

    if (events.size > 1) {
        DeviceGroup("Ещё для проверки", count = events.size - 1) {
            events.drop(1).forEachIndexed { index, event ->
                if (index > 0) DeviceDivider()

                AccessRow(event.title, UiR.drawable.pp_ui_clock, "${event.model ?: "Android"} · ${event.time.localTime()}") {
                    select(event.key)
                }
            }
        }
    }

    val title = if (events.isEmpty()) "Другие устройства" else "Мои устройства"
    DeviceGroup(title, count = displayed.size) {
        if (displayed.isEmpty()) {
            AccessRow("Других подключений нет", UiR.drawable.pp_ui_shield, "Вход выполнен только здесь")
        }

        displayed.forEachIndexed { index, device ->
            if (index > 0) DeviceDivider()

            DeviceRow(device) { select(device.key) }
        }
    }
}

@Composable
private fun HighlightCard(item: Highlight, event: Boolean, compact: Boolean, largeText: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val shortScreen = LocalConfiguration.current.screenHeightDp < 730
    val start = if (dark) Color(0xFF142F2B) else Color(0xFF102D80)
    val mid = if (dark) Color(0xFF1C5047) else Color(0xFF2256D5)
    val end = if (dark) Color(0xFF308575) else Color(0xFF568AFF)
    val detail = if (dark) Color(0xFFC0F7E7) else Color(0xFFE0ECFF)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .securityButton(onClick, 25.dp)
            .background(Brush.linearGradient(0f to start, .68f to mid, 1f to end))
            .heightIn(min = if (shortScreen) 166.dp else 187.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        val art = minOf(this.maxWidth * if (largeText) .28f else .41f, if (shortScreen) 136.dp else 160.dp)
        val verticalInset = if (shortScreen) 12.dp else 17.dp
        DeviceMapArt(Modifier.align(Alignment.CenterEnd).width(art))

        Column(Modifier.padding(start = if (compact) 15.dp else 19.dp, end = art, top = verticalInset, bottom = verticalInset)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (event) {
                    Box(
                        Modifier.size(14.dp).background(Color(0x26FFCB73), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Spacer(Modifier.size(7.dp).background(Color(0xFFFFD289), CircleShape))
                    }
                } else {
                    Icon(painterResource(UiR.drawable.pp_ui_shield), null, Modifier.size(17.dp), tint = detail)
                }

                Text(item.title, color = Color.White, style = MaterialTheme.typography.labelMedium)
            }

            Text(
                item.model ?: stringResource(R.string.security_android_device),
                modifier = Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                fontSize = if (compact) 20.sp else 23.sp,
            )
            Text(
                "${item.location} · ${item.time.deviceTimeLabel()}",
                modifier = Modifier.padding(top = 5.dp),
                color = detail,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                item.ip ?: "IP пока неизвестен",
                Modifier.padding(top = 2.dp),
                color = detail,
                style = MaterialTheme.typography.labelSmall,
            )

            Row(
                modifier = Modifier
                    .padding(top = 14.dp)
                    .background(Color.White, RoundedCornerShape(13.dp))
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    item.action,
                    modifier = Modifier.weight(1f, fill = false),
                    color = start,
                    style = MaterialTheme.typography.inlineAction,
                )
                Icon(painterResource(UiR.drawable.pp_ui_forward), null, Modifier.size(17.dp), tint = start)
            }
        }
    }
}
