package com.profpay.feature.settings.presentation.security.devices.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.LinkedDevice
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.core.ui.R as UiR

@Composable
internal fun DeviceGroup(
    title: String,
    count: Int? = null,
    onHelp: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = colors.onBackground)

            if (count != null) {
                Text(
                    count.toString(),
                    Modifier.background(colors.primary.copy(alpha = .09f), RoundedCornerShape(8.dp)).padding(6.dp, 2.dp),
                    color = colors.primary,
                    style = MaterialTheme.typography.labelMedium,
                )
            }

            if (onHelp != null) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onHelp, modifier = Modifier.size(22.dp)) {
                    Icon(
                        painterResource(UiR.drawable.pp_ui_smart_help),
                        "Как защищены мои кошельки",
                        Modifier.size(18.dp),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        }

        Column(Modifier.fillMaxWidth().securitySurface().animateContentSize(tween(240))) {
            content()
        }
    }
}

@Composable
internal fun DeviceRow(device: LinkedDevice, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val place = device.city?.takeIf { it.isNotBlank() } ?: device.country?.takeIf { it.isNotBlank() }
    val subtitle = buildAnnotatedString {
        if (device.current) {
            withStyle(SpanStyle(color = colors.greenColor)) { append("Этот телефон") }
        } else {
            append(device.lastSeen.deviceTimeLabel())
        }

        if (place != null) append(" · $place")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 77.dp)
            .padding(horizontal = 15.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DeviceIllustration(device.model, device.current, Modifier.size(37.dp, 47.dp))

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DeviceName(device.model ?: "Устройство Android")
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            device.ip?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall) }
        }

        DeviceChevron()
    }
}

@Composable
internal fun ProfileProtection(
    status: DeviceStatus?,
    securityEnabled: Boolean,
    showSystemSettings: Boolean,
    onFile: () -> Unit,
    onHelp: () -> Unit,
    openSettings: () -> Unit,
    openReserve: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    DeviceGroup("Защита профиля", onHelp = onHelp) {
        if (status != null) {
            val protection = status.protection
            val note = when {
                !protection.enabled -> "Включить подтверждение входов"
                !protection.hasRecoveryFile -> "Нет файла · Создать новый"
                else -> "Сохранён · Создать новый"
            }
            val tone = if (protection.hasRecoveryFile) colors.greenColor else colors.onSurfaceVariant

            AccessRow("Резервный файл", UiR.drawable.pp_ui_device_recovery_file, note, tone, onFile)
            DeviceDivider()
        }

        if (showSystemSettings) {
            val note = if (securityEnabled) "Включены в Android" else "Выключены в Android"
            AccessRow("Уведомления о входах", UiR.drawable.pp_ui_settings_bell, note, onClick = openSettings)
        } else {
            AccessRow("Предупреждения внутри приложения", UiR.drawable.pp_ui_settings_bell)
        }

        DeviceDivider()
        AccessRow("Системный TRX", UiR.drawable.pp_ui_wallet, onClick = openReserve)
    }
}

@Composable
internal fun AccessRow(
    title: String,
    @DrawableRes icon: Int,
    subtitle: String? = null,
    tone: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(action)
            .heightIn(min = 63.dp)
            .padding(horizontal = 15.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(37.dp).background(colors.primary.copy(alpha = .09f), RoundedCornerShape(13.dp)), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(21.dp), tint = colors.primary)
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            DeviceName(title)
            if (subtitle != null) Text(subtitle, color = tone, style = MaterialTheme.typography.labelSmall)
        }

        if (onClick != null) DeviceChevron()
    }
}

@Composable
private fun DeviceName(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        letterSpacing = (-.36).sp,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun DeviceChevron() {
    Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.outline)
}

@Composable
internal fun DeviceDivider() {
    HorizontalDivider(Modifier.padding(start = 65.dp, end = 15.dp), color = MaterialTheme.colorScheme.outlineVariant)
}
