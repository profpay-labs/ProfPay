package com.profpay.wallet.presentation.ui.feature.wallet.walletInfo

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferErrorMapper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val syncFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))

internal fun WalletHistoryStatus.lastSyncLabel(): String? = lastSuccessAt?.let {
    val date = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
    if (date.toLocalDate() == LocalDate.now()) date.format(clockFormat) else date.format(syncFormat)
}

@Composable
internal fun WalletSyncStatus(
    status: WalletHistoryStatus,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    val time = status.lastSyncLabel()
    val warning = status.unavailable || status.reserveHistoryUnavailable || status.balanceUnavailable
    val color = when {
        !warning -> textColor
        MaterialTheme.colorScheme.isGraphite -> MaterialTheme.colorScheme.error
        else -> Color(0xFFFFDBCC)
    }
    val label = when {
        status.unavailable && time == null -> "Не удалось обновить историю"
        status.unavailable -> "История на " + time
        status.balanceUnavailable -> "Не удалось обновить балансы"
        status.reserveHistoryUnavailable -> "История Системного TRX недоступна"
        time != null -> "Обновлено " + time
        else -> "Синхронизация…"
    }
    val icon = when {
        warning -> Icons.Outlined.Warning
        time == null -> Icons.Outlined.Refresh
        else -> Icons.Outlined.CheckCircle
    }

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        val upToDate = !warning && time != null
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = if (upToDate) Color(0xFF8BF0CB) else color,
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

@Composable
internal fun WalletPartialAlert(status: WalletHistoryStatus, onAcknowledged: (String) -> Unit) {
    if (status.partial != null && status.requestId != null) {
        val requestId = requireNotNull(status.requestId)
        val message = TransferErrorMapper.previous(requireNotNull(status.partial)).message
        key(requestId) {
            PrismError(
                title = "Перевод выполнен частично",
                message = message,
                actionLabel = "Понятно",
                onAction = { onAcknowledged(requestId) },
                onDismiss = null,
            )
        }
    }
}
