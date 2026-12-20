package com.profpay.wallet.presentation.ui.screens.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.data.user.dto.PendingProfileDevice
import com.profpay.data.user.dto.ProfileProtectionStatus
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceNote

@Composable
internal fun LoginFacts(
    timeLabel: String,
    time: Long,
    place: String,
    ip: String?,
    modifier: Modifier = Modifier,
    device: String? = null,
    wallet: String? = null,
    openDevices: (() -> Unit)? = null,
    compact: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp))
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 3.dp),
    ) {
        if (device != null) {
            LoginFact(R.drawable.pp_settings_phone, "Устройство", device, compact, onClick = openDevices)
            HorizontalDivider(Modifier.padding(start = 27.dp))
        }

        LoginFact(R.drawable.pp_clock, timeLabel, time.deviceTimeLabel(), compact)
        HorizontalDivider(Modifier.padding(start = 27.dp))
        LoginFact(R.drawable.pp_signin_place, "Место по IP", place, compact)
        HorizontalDivider(Modifier.padding(start = 27.dp))
        LoginFact(R.drawable.pp_signin_globe, "IP-адрес", ip?.takeIf(String::isNotBlank) ?: "Нет данных", compact)

        if (wallet != null) {
            HorizontalDivider(Modifier.padding(start = 27.dp))
            LoginFact(R.drawable.pp_wallet, "Кошелёк", wallet.shortWallet(), compact)
        }
    }
}

@Composable
private fun LoginFact(
    @DrawableRes icon: Int,
    label: String,
    value: String,
    compact: Boolean,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val minHeight = when {
        onClick != null -> 48.dp
        compact -> 29.dp
        else -> 39.dp
    }

    val action = if (onClick != null) {
        Modifier.clickable(onClickLabel = "Все устройства", onClick = onClick)
    } else {
        Modifier
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(action)
            .heightIn(min = minHeight)
            .padding(vertical = if (compact) 4.dp else 9.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp),
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        Text(
            text = label,
            modifier = Modifier.weight(.42f),
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurfaceVariant,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
        )
        Text(
            text = value,
            modifier = Modifier.weight(.58f),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurface,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.End,
        )

        if (onClick != null) {
            Icon(painterResource(R.drawable.pp_right), null, Modifier.size(16.dp), tint = colors.primary)
        }
    }
}

@Composable
internal fun DeviceRequestReview(
    request: PendingProfileDevice,
    protection: ProfileProtectionStatus,
    busy: Boolean,
    onBack: () -> Unit,
    decide: (Boolean) -> Unit,
) {
    val merging = request.mergeToken != null
    val title = if (merging) "Объединить профили?" else "Разрешить вход?"

    DeviceAccessSheet(title = title, onDismiss = onBack) {
        if (merging) {
            MergeRequestDetails(request, protection.hasRecoveryFile)
        } else {
            SheetText("Разрешите вход, только если сами открываете ProfPay на этом устройстве.")
            LoginFacts(
                timeLabel = "Запрос",
                time = request.createdAt,
                place = devicePlace(request.city, request.country),
                ip = request.ip,
                device = request.model?.takeIf(String::isNotBlank) ?: "Устройство Android",
            )

            DeviceNote(loginLocationHint(request.ip), warning = true)
        }

        DecisionButtons(
            reject = "Отклонить",
            accept = if (merging) "Объединить" else "Разрешить",
            canAccept = !busy && (!merging || !request.mergeTarget.isNullOrBlank()),
            canReject = !busy,
            onReject = { decide(false) },
            onAccept = { decide(true) },
        )
        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Назад") }
    }
}

internal fun loginLocationHint(ip: String?): String = if (ip.isNullOrBlank()) {
    "Данных о сети нет. Сверьте устройство и время входа."
} else {
    "Город определён по IP. Из-за VPN или мобильной сети он может отличаться."
}
