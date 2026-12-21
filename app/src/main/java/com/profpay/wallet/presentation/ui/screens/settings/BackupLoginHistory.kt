package com.profpay.wallet.presentation.ui.screens.settings

import com.profpay.domain.user.model.BackupLogin
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("ru"))
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

internal class BackupLoginHistory(
    logins: List<BackupLogin>,
    private val zone: ZoneId,
) {
    val latest: BackupLogin?
    val previousByDay: Map<LocalDate, List<BackupLogin>>

    init {
        val ordered = logins.sortedByDescending(BackupLogin::at)
        latest = ordered.firstOrNull()

        // id относится к файлу. Удаляем из списка только первое событие, даже если копию использовали повторно.
        previousByDay = ordered.drop(1).groupBy { Instant.ofEpochMilli(it.at).atZone(zone).toLocalDate() }
    }

    fun time(login: BackupLogin): String = Instant.ofEpochMilli(login.at).atZone(zone).format(timeFormat)
}

internal fun LocalDate.backupDayLabel(today: LocalDate): String = when {
    this == today -> "Сегодня"
    this == today.minusDays(1) -> "Вчера"
    year == today.year -> format(dayFormat)
    else -> "${format(dayFormat)} $year"
}

internal val BackupLogin.deviceName: String
    get() = model?.trim()?.takeIf(String::isNotEmpty) ?: "Устройство"

internal val BackupLogin.ipAddress: String?
    get() = ip?.trim()?.takeIf(String::isNotEmpty)

internal val BackupLogin.copyLabel: String
    get() = "Копия ${id.take(8)}"
