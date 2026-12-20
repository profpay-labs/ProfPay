package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ActivityNotFoundException
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.data.user.dto.LinkedDevice
import com.profpay.data.user.dto.LoginAlert
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAction
import com.profpay.wallet.presentation.ui.feature.settings.DeviceNote
import com.profpay.wallet.presentation.ui.feature.settings.DeviceSheetIcon

internal fun devicePlace(city: String?, country: String?): String =
    listOfNotNull(city?.takeIf(String::isNotBlank), country?.takeIf(String::isNotBlank))
        .distinct()
        .joinToString(", ")
        .ifBlank { "Место не определено" }

@Composable
internal fun DeviceFacts(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
internal fun FactRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            label,
            modifier = Modifier.weight(.42f),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
        )
        Text(
            value,
            modifier = Modifier.weight(.58f),
            color = colors.onSurface,
            style = MaterialTheme.typography.labelMedium,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
internal fun DeviceInformationSheet(device: LinkedDevice, onDismiss: () -> Unit, previous: Boolean = false) {
    DeviceAccessSheet(
        title = device.model ?: "Устройство Android",
        onDismiss = onDismiss,
        illustration = { DeviceIllustration(device.model, device.current, Modifier.size(62.dp, 78.dp)) },
    ) {
        if (previous) {
            DeviceNote("У этой установки нет доступа к профилю. Здесь сохранена только информация о прошлых входах.")
        }

        DeviceFacts {
            FactRow("Первый вход", device.linkedAt.localTime())
            FactRow("Последняя связь", device.lastSeen.localTime())
            device.loginAt?.let { FactRow("Последний вход", it.localTime()) }
            FactRow("IP входа", device.ip ?: "Пока нет данных")
            FactRow("Место входа", devicePlace(device.city, device.country))
        }

        SheetText("Место входа определено приблизительно по IP. VPN и мобильная сеть могут показывать другой город.")
        if (device.ip == null) {
            SheetText("У старых подключений IP и место могут отсутствовать. Они появятся после нового успешного входа.")
        }

        AttributionLink()
        DeviceAction("Понятно", onClick = onDismiss)
    }
}

@Composable
internal fun LoginAlertSheet(
    alert: LoginAlert,
    busy: Boolean,
    onDismiss: () -> Unit,
    openDevices: (() -> Unit)? = null,
    acknowledge: () -> Unit,
) {
    var risk by rememberSaveable(alert.id) { mutableStateOf(false) }

    DeviceAccessSheet(
        title = if (risk) "Не узнаёте устройство?" else "Это вы вошли?",
        onDismiss = onDismiss,
        illustration = if (risk) {
            { DeviceSheetIcon(R.drawable.pp_security_emergency, MaterialTheme.colorScheme.error) }
        } else {
            null
        },
    ) {
        if (risk) {
            SheetParagraph(
                "Seed-фраза могла стать известна другому человеку",
                "Смена PIN-кода не закроет доступ на другом устройстве. Создайте кошелёк с новой " +
                    "seed-фразой на доверенном телефоне и переведите туда средства.",
            )
            SheetParagraph(
                "Проверьте Системный TRX",
                "Если его ключ тоже стал известен постороннему, используйте новый адрес. " +
                    "Не удаляйте единственную резервную копию до переноса средств.",
            )

            DeviceNote("Предупреждение об этом входе останется в приложении.")
            DeviceAction("Понятно", onClick = onDismiss)
        } else {
            SheetText("На этом устройстве уже вошли в ваш кошелёк. Узнаёте его?")
            LoginFacts(
                timeLabel = "Вход",
                time = alert.at,
                place = devicePlace(alert.city, alert.country),
                ip = alert.ip,
                device = alert.model?.takeIf(String::isNotBlank) ?: "Устройство Android",
                wallet = alert.wallet,
            )
            DeviceNote(loginLocationHint(alert.ip))
            DecisionButtons("Не узнаю", "Это мой вход", !busy, onReject = { risk = true }, onAccept = acknowledge)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextButton(onClick = openDevices ?: onDismiss, modifier = Modifier.weight(1f)) {
                    Text(if (openDevices == null) "Назад" else "Все устройства", textAlign = TextAlign.Center)
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { AttributionLink() }
            }
        }
    }
}

@Composable
private fun AttributionLink() {
    val uri = LocalUriHandler.current
    var unavailable by rememberSaveable { mutableStateOf(false) }

    if (unavailable) {
        SheetText("Откройте db-ip.com в браузере.")
    } else {
        TextButton(onClick = {
            try {
                uri.openUri("https://db-ip.com")
            } catch (_: ActivityNotFoundException) {
                unavailable = true
            } catch (_: IllegalArgumentException) {
                unavailable = true
            }
        }) {
            Text("Геолокация · DB-IP", fontSize = 12.sp)
        }
    }
}

@Composable
internal fun DeviceHelpSheet(onDismiss: () -> Unit, openReserve: () -> Unit) {
    DeviceAccessSheet(
        title = "О доступе к кошельку",
        onDismiss = onDismiss,
        illustration = { DeviceSheetIcon(R.drawable.pp_shield) },
    ) {
        SheetParagraph(
            "IP и место входа",
            "Для безопасности сохраняем IP последнего успешного входа. Примерный город и страну " +
                "определяем на сервере, без передачи IP стороннему сервису.",
        )
        SheetParagraph(
            "Новые входы",
            "ProfPay хранит предупреждение до вашего подтверждения. Если push не дошёл, оно " +
                "появится после разблокировки и подключения к сети.",
        )
        SheetParagraph(
            "Доступ к средствам",
            "Seed-фраза даёт доступ к кошельку. Смена PIN-кода и экстренное удаление действуют " +
                "только на том телефоне, где вы их выполнили.",
        )
        SheetParagraph(
            "Перенос на другой телефон",
            "Файл .ppprofile нужен для восстановления доступа к профилю. Он не заменяет seed-фразу " +
                "и зашифрованную копию Системного TRX в формате .pptrx.",
        )

        DeviceAction("Открыть Системный TRX") {
            onDismiss()
            openReserve()
        }

        TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("Понятно") }
    }
}

@Composable
internal fun SheetParagraph(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.bodySmall, fontSize = 14.5.sp)
        SheetText(text)
    }
}

@Composable
internal fun SheetText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
