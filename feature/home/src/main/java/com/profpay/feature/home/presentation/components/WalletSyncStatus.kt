package com.profpay.feature.home.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.domain.transfer.model.SyncFreshness
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.theme.isGraphite
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm")
private val syncFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))

private fun SyncFreshness.lastSyncLabel(): String? = lastSuccessAt?.let {
    val date = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
    if (date.toLocalDate() == LocalDate.now()) date.format(clockFormat) else date.format(syncFormat)
}

@Composable
fun WalletSyncStatus(
    status: WalletHistoryStatus,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SyncIndicator(stringResource(R.string.home_sync_history), status.history, textColor)
        SyncIndicator(stringResource(R.string.home_sync_balances), status.balances, textColor)
        status.reserve?.let { SyncIndicator(stringResource(R.string.home_system_trx), it, textColor) }
    }
}

@Composable
private fun SyncIndicator(title: String, status: SyncFreshness, textColor: Color) {
    val time = status.lastSyncLabel()
    val warning = status.unavailable
    val color = when {
        !warning -> textColor
        MaterialTheme.colorScheme.isGraphite -> MaterialTheme.colorScheme.error
        else -> Color(0xFFFFDBCC)
    }
    val label = when {
        warning && time != null -> stringResource(R.string.home_sync_failed_with_time, title, time)
        warning -> stringResource(R.string.home_sync_failed, title)
        time != null -> stringResource(R.string.home_sync_with_time, title, time)
        else -> stringResource(R.string.home_sync_pending, title)
    }
    val icon = when {
        warning -> Icons.Outlined.Warning
        time == null -> Icons.Outlined.Refresh
        else -> Icons.Outlined.CheckCircle
    }

    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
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
