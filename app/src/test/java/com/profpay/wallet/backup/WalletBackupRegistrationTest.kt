package com.profpay.wallet.backup

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.profpay.core.common.WalletSpace
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.model.CipherData
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.repository.ProfileProtectionRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.Base64

class WalletBackupRegistrationTest {
    @Test
    fun losingTheRegistrationResponseKeepsTheSameFileAndRequestAfterRestart() = runTest {
        mockkObject(WalletSpace.Companion)
        try {
            every { WalletSpace.current } returns WalletSpace.Primary

            val preferences = preferences()
            val context = mockk<Context> {
                every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns preferences
            }
            val documents = mockk<BackupDocuments>(relaxUnitFun = true)
            val target = mockk<Uri>()
            every { documents.isDrive(target) } returns false

            val command = BackupRegistrationRecord("REGISTER", "backup-1", "public", listOf("root"), reserve = "reserve")
            val devices = mockk<ProfileProtectionRepository>()
            val file = SealedBackup(byteArrayOf(1, 2, 3), command, owner = 15L, revision = "r1", protectedKey = null)
            val confirmed = mockk<BackupInfo> {
                every { id } returns "backup-1"
                every { revoked } returns false
            }
            val history = BackupHistory(listOf(confirmed), emptyList())
            val serverRequests = mutableListOf<BackupRegistration>()
            coEvery { devices.registerBackup(any()) } coAnswers {
                serverRequests += firstArg<BackupRegistration>()
                if (serverRequests.size <= 2) throw NetworkError.TimeoutError(IOException("test timeout"))

                history
            }

            val failed = runCatching {
                service(context, devices, documents).save(file, listOf(target), requireDrive = false)
            }
            assertInstanceOf(NetworkError.TimeoutError::class.java, failed.exceptionOrNull())

            val restarted = service(context, devices, documents)
            assertEquals(history, restarted.history())
            val expected = BackupRegistration("backup-1", "public", listOf("root"), "reserve", drive = false)
            assertEquals(List(3) { expected }, serverRequests)
            assertTrue(preferences.all.isEmpty())
            verify(exactly = 1) { documents.write(target, any()) }
            coVerify(exactly = 3) { devices.registerBackup(any()) }
        } finally {
            unmockkObject(WalletSpace.Companion)
        }
    }

    @Test
    fun erasedBackupKeyLeavesTheRemoteHistoryReadableWithoutReplayingRegistration() = runTest {
        mockkObject(WalletSpace.Companion)
        try {
            every { WalletSpace.current } returns WalletSpace.Primary

            val preferences = preferences()
            preferences.edit().putString("pending_registration/15", "previous journal").commit()
            val context = mockk<Context> {
                every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns preferences
            }
            val history = BackupHistory(emptyList(), emptyList())
            val devices = mockk<ProfileProtectionRepository> {
                coEvery { listBackups() } returns history
            }

            val restarted = service(context, devices, mockk(), keyPresent = false)

            assertEquals(history, restarted.history())
            assertTrue(preferences.all.isEmpty())
            coVerify(exactly = 1) { devices.listBackups() }
        } finally {
            unmockkObject(WalletSpace.Companion)
        }
    }

    @Test
    fun previouslySavedRegistrationReplaysWithTheSameRootsAndReserve() = runTest {
        mockkObject(WalletSpace.Companion)
        try {
            every { WalletSpace.current } returns WalletSpace.Primary

            val oldRecord = """
                {
                    "owner":15,
                    "command":{"action":"REGISTER","id":"backup-1","publicKey":"public",
                               "roots":["root"],"reserve":"reserve"},
                    "drive":true,
                    "schedule":null
                }
            """.trimIndent()
            val preferences = preferences()
            val encoded = Base64.getEncoder().encodeToString(ByteArray(12) + oldRecord.encodeToByteArray())
            preferences.edit().putString("pending_registration/15", encoded).commit()

            val context = mockk<Context> {
                every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns preferences
            }
            val registration = BackupRegistration("backup-1", "public", listOf("root"), "reserve", drive = true)
            val history = BackupHistory(listOf(BackupInfo("backup-1", "DRIVE", 1, true, 0, false)), emptyList())
            val devices = mockk<ProfileProtectionRepository> {
                coEvery { registerBackup(registration) } returns history
            }

            val restarted = service(context, devices, mockk())

            assertEquals(history, restarted.history())
            assertTrue(preferences.all.isEmpty())
            coVerify(exactly = 1) { devices.registerBackup(registration) }
        } finally {
            unmockkObject(WalletSpace.Companion)
        }
    }

    @Test
    fun interruptedThreeFileSaveContinuesWithOnlyTheRemainingFiles() = runTest {
        for (written in 1..2) withDrive { drive ->
            drive.stopAfterWrite = written
            val failure = runCatching { drive.start() }.exceptionOrNull()
            assertInstanceOf(CancellationException::class.java, failure)
            assertEquals(drive.targets.take(written), drive.writes)
            assertTrue(drive.registrations.isEmpty())
            assertEquals(drive.targets.toSet(), drive.grants)

            val restarted = drive.restart()
            assertEquals(drive.history, restarted.history())

            drive.assertPublished()
            assertEquals(drive.targets, drive.writes)
            assertTrue(restarted.enabled)
            assertEquals(drive.targets.toSet(), drive.grants)
        }
    }

    @Test
    fun interruptionJustBeforeRegistrationKeepsTheFilesAndOriginalRegistrationId() = runTest {
        withDrive { drive ->
            drive.stopBeforeRegistration = true
            val failure = runCatching { drive.start() }.exceptionOrNull()
            assertInstanceOf(CancellationException::class.java, failure)
            assertEquals(drive.targets, drive.writes)
            assertTrue(drive.registrations.isEmpty())

            val restarted = drive.restart()
            assertEquals(drive.history, restarted.history())
            assertEquals(drive.history, restarted.history())

            drive.assertPublished()
            assertEquals(drive.targets, drive.writes)
            assertTrue(restarted.enabled)
        }
    }

    @Test
    fun anIncompleteSingleDriveFileResumesAndReleasesItsTemporaryGrant() = runTest {
        withDrive(automatic = false) { drive ->
            drive.stopDuringWrite = true
            val failure = runCatching { drive.start() }.exceptionOrNull()
            assertInstanceOf(CancellationException::class.java, failure)
            assertTrue(drive.registrations.isEmpty())

            val restarted = drive.restart()
            assertEquals(drive.history, restarted.history())

            drive.assertPublished()
            assertEquals(List(2) { drive.targets.single() }, drive.writes)
            assertFalse(restarted.enabled)
            assertTrue(drive.grants.isEmpty())
        }
    }

    @Test
    fun aChangedDriveFileIsNotOverwrittenOrRegisteredOnResume() = runTest {
        withDrive { drive ->
            drive.stopAfterWrite = 1
            assertInstanceOf(CancellationException::class.java, runCatching { drive.start() }.exceptionOrNull())
            val changed = drive.targets[1]
            val replacement = "replacement".encodeToByteArray()
            drive.files[changed] = replacement

            val restarted = drive.restart()
            val failure = runCatching { restarted.history() }.exceptionOrNull()
            assertInstanceOf(DriveBackupDestinationUnavailable::class.java, failure)

            assertArrayEquals(replacement, drive.files.getValue(changed))
            assertEquals(listOf(drive.targets.first()), drive.writes)
            assertTrue(drive.registrations.isEmpty())
            assertTrue(drive.grants.isEmpty())
            assertFalse(drive.prefs.contains("pending_registration/15"))
        }
    }

    @Test
    fun disablingAutomaticBackupsKeepsTheInProgressSaveWithoutActivatingRotation() = runTest {
        withDrive { drive ->
            drive.stopAfterWrite = 1
            assertInstanceOf(CancellationException::class.java, runCatching { drive.start() }.exceptionOrNull())
            val restarted = drive.restart()

            restarted.disable()
            assertEquals(drive.targets.toSet(), drive.grants)
            assertEquals(drive.history, restarted.history())

            drive.assertPublished()
            assertFalse(restarted.enabled)
            assertTrue(drive.grants.isEmpty())
        }
    }

    private suspend fun withDrive(automatic: Boolean = true, run: suspend (DriveFixture) -> Unit) {
        mockkObject(WalletSpace.Companion)
        mockkStatic(Uri::class)
        try {
            every { WalletSpace.current } returns WalletSpace.Primary
            run(DriveFixture(automatic))
        } finally {
            unmockkStatic(Uri::class)
            unmockkObject(WalletSpace.Companion)
        }
    }

    private inner class DriveFixture(automatic: Boolean) {
        val prefs = preferences()
        val targets = List(if (automatic) 3 else 1) { index ->
            val path = "content://drive/test-$index"
            val uri = mockk<Uri>()
            every { uri.toString() } returns path
            every { Uri.parse(path) } returns uri
            uri
        }
        val files = targets.associateWith { byteArrayOf() }.toMutableMap()
        val grants = mutableSetOf<Uri>()
        val writes = mutableListOf<Uri>()
        val registrations = mutableListOf<BackupRegistration>()
        var stopAfterWrite: Int? = null
        var stopBeforeRegistration = false
        var stopDuringWrite = false

        private val registration = BackupRegistration("drive-test", "public", listOf("root"), "reserve", drive = true)
        private val command = BackupRegistrationRecord("REGISTER", registration.id, "public", listOf("root"), "reserve")
        private val file = SealedBackup(
            byteArrayOf(11, 12, 13, 14), command, owner = 15L, revision = "r1",
            protectedKey = if (automatic) "wrapped-test-key" else null,
        )
        val history = BackupHistory(listOf(BackupInfo(registration.id, "DRIVE", 1, true, 0, false)), emptyList())
        private val context = mockk<Context> {
            every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns prefs
        }
        private val devices = mockk<ProfileProtectionRepository> {
            coEvery { registerBackup(any()) } coAnswers {
                assertTrue(targets.all { files.getValue(it).contentEquals(file.bytes) })
                registrations += firstArg<BackupRegistration>()
                history
            }
            coEvery { listBackups() } returns history
        }
        private val documents = mockk<BackupDocuments> {
            every { isDrive(any()) } returns true
            every { hasAccess(any()) } answers { firstArg<Uri>() in grants }
            every { remember(any()) } answers { grants += firstArg<Uri>() }
            every { release(any()) } answers { grants -= firstArg<Uri>() }
            every { read(any()) } answers { files.getValue(firstArg()).copyOf() }
            every { fingerprint(any()) } answers { digest(firstArg()) }
            every { write(any(), any(), any()) } answers {
                val target = firstArg<Uri>()
                val bytes = secondArg<ByteArray>()
                assertTrue(target in grants)
                assertTrue(prefs.contains("pending_registration/15"))
                assertEquals(digest(files.getValue(target)), thirdArg<String>())

                writes += target
                if (stopDuringWrite) {
                    stopDuringWrite = false
                    files[target] = bytes.copyOf(2)
                    throw CancellationException("Test interruption during write")
                }

                files[target] = bytes.copyOf()
                if (writes.size == stopAfterWrite) throw CancellationException("Test interruption after write")
            }
        }

        suspend fun start(): BackupHistory = restart().save(file, targets, requireDrive = true)

        fun restart(): WalletBackups = service(context, devices, documents, onAccess = {
            if (stopBeforeRegistration && writes.size == targets.size) {
                stopBeforeRegistration = false
                throw CancellationException("Test interruption before registration")
            }
        })

        fun assertPublished() {
            assertEquals(listOf(registration), registrations)
            targets.forEach { assertArrayEquals(file.bytes, files.getValue(it)) }
            assertFalse(prefs.contains("pending_registration/15"))
        }

        private fun digest(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    }

    private fun service(
        context: Context,
        devices: ProfileProtectionRepository,
        documents: BackupDocuments,
        keyPresent: Boolean = true,
        onAccess: () -> Unit = {},
    ): WalletBackups {
        val crypto = mockk<CryptoManager> {
            every { hasKey(AUTO_BACKUP_ALIAS) } returns keyPresent
            every { encrypt(any(), any()) } answers { CipherData(ByteArray(12), secondArg()) }
            every { decrypt(any(), any(), any()) } answers { thirdArg() }
        }

        return WalletBackups(
            context = context,
            db = mockk(),
            store = mockk { coEvery { requireAccess() } coAnswers { onAccess() } },
            profile = mockk { coEvery { getUserId() } returns 15L },
            devices = devices,
            enrollment = mockk(),
            documents = documents,
            crypto = crypto,
        )
    }

    private fun preferences(): SharedPreferences {
        val persisted = mutableMapOf<String, String?>()
        val preferences = mockk<SharedPreferences>()
        every { preferences.all } answers { persisted.toMap() }
        every { preferences.contains(any()) } answers { persisted.containsKey(firstArg()) }
        every { preferences.getString(any(), null) } answers { persisted[firstArg<String>()] }
        every { preferences.edit() } answers {
            val changes = mutableMapOf<String, String?>()
            val edit = mockk<SharedPreferences.Editor>()
            every { edit.putString(any(), any()) } answers {
                changes[firstArg()] = secondArg()
                edit
            }
            every { edit.remove(any()) } answers {
                changes[firstArg()] = null
                edit
            }
            every { edit.commit() } answers {
                for ((key, value) in changes) {
                    if (value == null) persisted.remove(key) else persisted[key] = value
                }
                true
            }
            edit
        }

        return preferences
    }
}
