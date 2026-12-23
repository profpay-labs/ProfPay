package com.profpay.feature.settings.presentation.security.devices.requests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.core.ui.components.access.DeviceAction
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.model.ProfileProtectionStatus
import com.profpay.feature.settings.presentation.security.devices.components.RecoveryFolderArt
import com.profpay.feature.settings.presentation.security.devices.components.SheetParagraph
import com.profpay.feature.settings.presentation.security.devices.components.SheetText
import com.profpay.feature.settings.presentation.security.devices.components.devicePlace
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun MergeRequestDetails(
    request: PendingProfileDevice,
    hasRecoveryFile: Boolean,
    openDevices: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val target = request.mergeTarget

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 12.dp),
    ) {
        if (target.isNullOrBlank()) {
            Text(
                "Адрес профиля не получен. Закройте окно и обновите список устройств.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.error,
                textAlign = TextAlign.Center,
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "Все кошельки этого профиля перейдут в профиль с адресом",
                    style = MaterialTheme.typography.detail.copy(lineBreak = LineBreak.Heading),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                // Адрес назначения нужно сверить целиком до подтверждения.
                Text(
                    text = target,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = colors.primary,
                    textAlign = TextAlign.Center,
                )
            }
        }

        LoginFacts(
            timeLabel = "Запрос",
            time = request.createdAt,
            place = devicePlace(request.city, request.country),
            ip = request.ip,
            device = request.model?.takeIf(String::isNotBlank) ?: "Устройство Android",
            openDevices = openDevices,
            compact = compact,
        )

        val warning = buildString {
            append("Объединение необратимо.")
            if (hasRecoveryFile) {
                append(" Резервный файл этого профиля перестанет действовать.")
            }

            append(" На этом телефоне может понадобиться повторно подтвердить вход.")
            append(" При отказе импорт отменится.")
        }
        DeviceNote(warning, warning = true)
    }
}

@Composable
internal fun DecisionButtons(
    reject: String,
    accept: String,
    canAccept: Boolean,
    canReject: Boolean = true,
    onReject: () -> Unit,
    onAccept: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)

    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val button = Modifier.weight(1f).widthIn(min = 116.dp).heightIn(min = 49.dp)
        Button(
            onClick = onReject,
            modifier = button,
            shape = shape,
            enabled = canReject,
            contentPadding = PaddingValues(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (colors.isGraphite) Color(0xFF422824) else Color(0xFFFFEFEE),
                contentColor = if (colors.isGraphite) Color(0xFFFFABA2) else Color(0xFFB43B32),
            ),
        ) {
            Text(reject, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }

        Button(
            onClick = onAccept,
            modifier = button,
            shape = shape,
            enabled = canAccept,
            contentPadding = PaddingValues(8.dp),
        ) {
            Text(accept, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun RecoveryFileSheet(
    protection: ProfileProtectionStatus,
    busy: Boolean,
    onDismiss: () -> Unit,
    afterMerge: Boolean = false,
    create: () -> Unit,
) {
    val title = when {
        afterMerge -> "Профили объединены"
        !protection.enabled -> "Защитите вход в ProfPay"
        !protection.hasRecoveryFile -> "Нужен новый файл"
        else -> "Резервный файл сохранён"
    }

    DeviceAccessSheet(
        title = title,
        onDismiss = onDismiss,
        illustration = {
            Box(Modifier.fillMaxWidth().padding(top = 5.dp), contentAlignment = Alignment.Center) {
                RecoveryFolderArt(Modifier.size(108.dp, 86.dp))
            }
        },
    ) {
        val description = when {
            afterMerge ->
                "У профиля пока нет резервного файла. Сохраните его сейчас, чтобы подтвердить вход, " +
                    "если потеряете этот телефон. На устройствах другого профиля войдите заново."

            !protection.enabled ->
                "Создайте резервный файл на первом телефоне. " +
                    "После этого для входа с нового устройства потребуется подтверждение."

            !protection.hasRecoveryFile -> "Действующего резервного файла нет. Сохраните новый на случай потери телефона."

            else ->
                "Вход с нового телефона нужно подтвердить. " +
                    "Если старый телефон недоступен, используйте файл и пароль вместе с seed-фразой."
        }
        SheetText(description)

        SheetParagraph("Одно восстановление", "После восстановления создайте новый файл и храните его отдельно от seed-фразы.")
        SheetParagraph("Защита действует в ProfPay", "По seed-фразе можно открыть кошелёк в другом приложении.")

        if (protection.hasRecoveryFile) {
            DeviceNote("После замены прежний файл перестанет действовать.")
        }

        val action = if (protection.enabled) "Создать новый файл" else "Создать резервный файл"
        DeviceAction(action, enabled = !busy, onClick = create)
    }
}
