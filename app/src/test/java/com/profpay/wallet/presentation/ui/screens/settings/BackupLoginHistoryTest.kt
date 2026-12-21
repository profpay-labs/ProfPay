package com.profpay.wallet.presentation.ui.screens.settings

import com.profpay.domain.user.model.BackupLogin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class BackupLoginHistoryTest {
    private val zone = ZoneOffset.ofHours(3)
    private val midnight = Instant.parse("2026-12-19T21:00:00Z").toEpochMilli()
    private val today = LocalDate.of(2026, 12, 20)

    @Test
    fun onlyNewestEventLeavesTimelineEvenForRepeatedUsesOfOneFile() {
        val latest = BackupLogin("same-file", at = midnight + 60_000)
        val sameDay = BackupLogin("same-file", at = midnight)
        val beforeMidnight = BackupLogin("same-file", at = midnight - 1)
        val earlier = BackupLogin("other-file", at = midnight - 30_000)

        val history = BackupLoginHistory(listOf(earlier, sameDay, beforeMidnight, latest), zone)

        assertEquals(latest, history.latest)
        assertEquals(listOf(today, today.minusDays(1)), history.previousByDay.keys.toList())
        assertEquals(listOf(sameDay), history.previousByDay[today])
        assertEquals(listOf(beforeMidnight, earlier), history.previousByDay[today.minusDays(1)])
        assertEquals("00:00", history.time(sameDay))
        assertEquals("23:59", history.time(beforeMidnight))
    }

    @Test
    fun simultaneousEventsRetainServerOrderAndMultiplicity() {
        val first = BackupLogin("first", at = midnight)
        val second = BackupLogin("second", at = midnight)

        val history = BackupLoginHistory(listOf(first, second, first), zone)

        assertEquals(first, history.latest)
        assertEquals(listOf(second, first), history.previousByDay[today])
    }

    @Test
    fun noPreviousGroupWhenThereAreFewerThanTwoLogins() {
        val empty = BackupLoginHistory(emptyList(), zone)
        val single = BackupLoginHistory(listOf(BackupLogin("one", at = midnight)), zone)

        assertNull(empty.latest)
        assertTrue(empty.previousByDay.isEmpty())
        assertTrue(single.previousByDay.isEmpty())
    }

    @Test
    fun dayLabelsDistinguishYearsAndCalendarYesterday() {
        assertEquals("Сегодня", today.backupDayLabel(today))
        assertEquals("Вчера", today.minusDays(1).backupDayLabel(today))
        assertEquals("16 декабря", today.minusDays(4).backupDayLabel(today))
        assertEquals("20 декабря 2025", today.minusYears(1).backupDayLabel(today))
        assertEquals("Вчера", LocalDate.of(2025, 12, 31).backupDayLabel(LocalDate.of(2026, 1, 1)))
    }
}
