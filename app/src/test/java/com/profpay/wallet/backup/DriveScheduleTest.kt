package com.profpay.wallet.backup

import com.profpay.data.user.dto.BackupCommand
import java.util.UUID
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class DriveScheduleTest {
    @Test
    fun interruptedRotationAcceptsOnlyTheOriginalOrTheVerifiedReplacement() {
        val originalId = UUID.randomUUID().toString()
        val replacementId = UUID.randomUUID().toString()
        val original = (1..3).map { DriveVersion("content://test/$it", "original", originalId) }
        val command = BackupCommand("REGISTER", replacementId, storage = "DRIVE")
        val pending = PendingDriveVersion(command, "updated", "replacement")
        val plan = DriveSchedule(1, emptySet(), null, "initial", "", original, pending)

        val recovered = Json.decodeFromString<DriveSchedule>(Json.encodeToString(plan))
        val unchanged = recovered.resolve("original")
        assertNull(unchanged.pending)
        assertEquals(original, unchanged.versions)
        assertEquals("initial", unchanged.revision)

        val updated = recovered.resolve("replacement")
        assertNull(updated.pending)
        assertEquals("updated", updated.revision)
        assertEquals(original.drop(1), updated.versions.take(2))
        assertEquals(DriveVersion(original.first().uri, "replacement", replacementId), updated.versions.last())

        assertThrows(IllegalStateException::class.java) { recovered.resolve("unrelated") }
    }
}
