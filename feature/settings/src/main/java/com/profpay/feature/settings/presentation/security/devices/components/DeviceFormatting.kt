package com.profpay.feature.settings.presentation.security.devices.components

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val deviceTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

fun Long.localTime(): String = deviceTime.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

private val timeOnly = DateTimeFormatter.ofPattern("HH:mm")
private val shortTime = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))

internal fun Long.loginTimeLabel(): String {
    val instant = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

    return if (instant.toLocalDate() == LocalDate.now(instant.zone)) instant.format(timeOnly) else deviceTimeLabel()
}

fun Long.deviceTimeLabel(): String {
    val instant = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
    val today = LocalDate.now(instant.zone)

    return when (instant.toLocalDate()) {
        today -> "Сегодня, ${instant.format(timeOnly)}"
        today.minusDays(1) -> "Вчера, ${instant.format(timeOnly)}"
        else -> if (instant.year == today.year) instant.format(shortTime) else localTime()
    }
}

internal fun String.shortWallet() = take(6) + "…" + takeLast(5)
