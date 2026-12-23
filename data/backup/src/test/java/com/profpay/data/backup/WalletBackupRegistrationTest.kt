package com.profpay.data.backup

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import androidx.room.InvalidationTracker
import com.profpay.core.common.WalletSpace
import com.profpay.core.database.AppDatabase
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.backup.AUTO_BACKUP_ALIAS
import com.profpay.core.security.model.CipherData
import com.profpay.data.backup.document.BackupDocuments
import com.profpay.domain.user.model.BackupHistory
import com.profpay.domain.user.model.BackupInfo
import com.profpay.domain.user.model.BackupRegistration
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.exception.DriveBackupDestinationUnavailable
import com.profpay.core.security.lock.WalletSession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WalletBackupRegistrationTest {
    private val session = WalletSession(ActiveWalletManager.Selection(1L), mockk())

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
            val listed = BackupHistory(listOf(BackupInfo("previous", "FILE", 1, false, 1, false)), emptyList())
            coEvery { devices.listBackups() } returns listed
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
            assertEquals(listed, restarted.history())
            assertTrue(restarted.saveStatus().pending)
            assertEquals(2, serverRequests.size)

            assertEquals(history, restarted.resumePendingSave(session))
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
            preferences.edit(commit = true) { putString("pending_registration/15", "previous journal") }
            val context = mockk<Context> {
                every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns preferences
            }
            val history = BackupHistory(emptyList(), emptyList())
            val devices = mockk<ProfileProtectionRepository> {
                coEvery { listBackups() } returns history
            }

            val restarted = service(context, devices, mockk(), keyPresent = false)

            assertEquals(history, restarted.history())
            assertTrue(preferences.contains("pending_registration/15"))
            assertFalse(restarted.saveStatus().pending)

            assertEquals(null, restarted.resumePendingSave(session))
            assertTrue(preferences.all.isEmpty())
            coVerify(exactly = 1) { devices.listBackups() }
            coVerify(exactly = 0) { devices.registerBackup(any()) }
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
            preferences.edit(commit = true) { putString("pending_registration/15", encoded) }

            val context = mockk<Context> {
                every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns preferences
            }
            val registration = BackupRegistration("backup-1", "public", listOf("root"), "reserve", drive = true)
            val history = BackupHistory(listOf(BackupInfo("backup-1", "DRIVE", 1, true, 0, false)), emptyList())
            val devices = mockk<ProfileProtectionRepository> {
                coEvery { registerBackup(registration) } returns history
            }

            val restarted = service(context, devices, mockk())

            assertEquals(history, restarted.resumePendingSave(session))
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
            assertEquals(drive.listed, restarted.history())
            assertTrue(restarted.saveStatus().pending)
            assertEquals(drive.history, restarted.resumePendingSave(session))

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
            assertEquals(drive.listed, restarted.history())
            assertEquals(drive.history, restarted.resumePendingSave(session))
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
            assertEquals(drive.listed, restarted.history())
            assertTrue(restarted.saveStatus().pending)
            assertEquals(drive.history, restarted.resumePendingSave(session))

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
            assertEquals(drive.listed, restarted.history())
            val failure = runCatching { restarted.resumePendingSave(session) }.exceptionOrNull()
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
            assertEquals(drive.history, restarted.resumePendingSave(session))

            drive.assertPublished()
            assertFalse(restarted.enabled)
            assertTrue(drive.grants.isEmpty())
        }
    }

    @Test
    fun listReturnsExistingCopiesWhileRegistrationHoldsTheWriteLock() = runTest {
        withDrive(automatic = false) { drive ->
            val backups = drive.restart()
            val release = CompletableDeferred<Unit>()
            drive.registrationGate = release
            val save = async { drive.start(backups) }
            runCurrent()
            assertFalse(save.isCompleted)

            val list = async { backups.history() }
            runCurrent()

            assertTrue(list.isCompleted)
            assertEquals(drive.listed, list.await())
            assertTrue(backups.saveStatus().pending)
            assertEquals(drive.targets, drive.writes)
            assertEquals(1, drive.registrations.size)

            release.complete(Unit)
            assertEquals(drive.history, save.await())
            assertEquals(drive.history, backups.history())
            assertFalse(backups.saveStatus().pending)
        }
    }

    @Test
    fun failedJournalCommitStopsBeforeWritingToDriveOrRegistering() = runTest {
        withDrive { drive ->
            val editor = mockk<SharedPreferences.Editor>()
            every { editor.putString(any(), any()) } returns editor
            every { editor.commit() } returns false
            every { drive.prefs.edit() } returns editor

            val failure = runCatching { drive.start() }.exceptionOrNull()

            assertInstanceOf(IllegalStateException::class.java, failure)
            assertTrue(drive.writes.isEmpty())
            assertTrue(drive.registrations.isEmpty())
        }
    }

    @Test
    fun driveFailureLeavesTheListAvailableAndTheJournalResumesTheSameSave() = runTest {
        withDrive { drive ->
            drive.stopAfterWrite = 1
            assertInstanceOf(CancellationException::class.java, runCatching { drive.start() }.exceptionOrNull())
            val backups = drive.restart()
            drive.driveUnavailable = true

            assertInstanceOf(IOException::class.java, runCatching { backups.resumePendingSave(session) }.exceptionOrNull())
            assertEquals(drive.listed, backups.history())
            assertTrue(backups.saveStatus().pending)
            assertEquals(drive.targets.take(1), drive.writes)
            assertTrue(drive.registrations.isEmpty())

            drive.driveUnavailable = false
            assertEquals(drive.history, backups.resumePendingSave(session))

            drive.assertPublished()
            assertEquals(drive.targets, drive.writes)
        }
    }

    @Test
    fun newJournalWakesTheObserverWithoutAnotherRoomInvalidation() = runTest {
        withDrive(automatic = false) { drive ->
            val backups = drive.restart()
            val observer = backgroundScope.launch { backups.observe(session) }
            runCurrent()
            assertTrue(drive.registrations.isEmpty())
            drive.stopDuringWrite = true

            val failure = runCatching { drive.start(backups) }.exceptionOrNull()
            assertInstanceOf(CancellationException::class.java, failure)
            runCurrent()

            drive.assertPublished()
            assertEquals(List(2) { drive.targets.single() }, drive.writes)
            assertTrue(drive.grants.isEmpty())
            observer.cancel()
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
        var driveUnavailable = false
        var registrationGate: CompletableDeferred<Unit>? = null
        private var published = false

        private val registration = BackupRegistration("drive-test", "public", listOf("root"), "reserve", drive = true)
        private val command = BackupRegistrationRecord("REGISTER", registration.id, "public", listOf("root"), "reserve")
        private val file = SealedBackup(
            byteArrayOf(11, 12, 13, 14), command, owner = 15L, revision = "r1",
            protectedKey = if (automatic) "wrapped-test-key" else null,
        )
        val history = BackupHistory(listOf(BackupInfo(registration.id, "DRIVE", 1, true, 0, false)), emptyList())
        val listed = BackupHistory(listOf(BackupInfo("previous", "FILE", 1, false, 1, false)), emptyList())
        private val context = mockk<Context> {
            every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns prefs
        }
        private val devices = mockk<ProfileProtectionRepository> {
            coEvery { registerBackup(any()) } coAnswers {
                assertTrue(targets.all { files.getValue(it).contentEquals(file.bytes) })
                registrations += firstArg<BackupRegistration>()
                registrationGate?.await()
                published = true
                history
            }
            coEvery { listBackups() } answers { if (published) history else listed }
        }
        private val documents = mockk<BackupDocuments> {
            every { isDrive(any()) } returns true
            every { hasAccess(any()) } answers { firstArg<Uri>() in grants }
            every { remember(any()) } answers { grants += firstArg<Uri>() }
            every { release(any()) } answers { grants -= firstArg<Uri>() }
            every { read(any()) } answers {
                if (driveUnavailable) throw IOException("Drive unavailable")

                files.getValue(firstArg()).copyOf()
            }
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

        suspend fun start(backups: WalletBackups = restart()): BackupHistory =
            backups.save(file, targets, requireDrive = true)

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

        val inventory = MutableStateFlow(setOf("wallet_profile"))
        val tracker = mockk<InvalidationTracker> {
            every { createFlow("wallet_profile", "addresses", "central_address") } returns inventory
        }
        val db = mockk<AppDatabase> { every { invalidationTracker } returns tracker }

        return WalletBackups(
            context = context,
            db = db,
            store = mockk {
                coEvery { requireAccess() } coAnswers { onAccess() }
                coEvery { requireAccess(session) } coAnswers { onAccess() }
            },
            profile = mockk { coEvery { getUserId() } returns 15L },
            devices = devices,
            enrollment = mockk(),
            documents = documents,
            crypto = crypto,
            io = Dispatchers.Unconfined,
        )
    }

    private fun preferences(): SharedPreferences {
        val persisted = mutableMapOf<String, String?>()
        val preferences = mockk<SharedPreferences>()
        every { preferences.all } answers { persisted.toMap() }
        every { preferences.contains(any()) } answers { persisted.containsKey(firstArg()) }
        every { preferences.getString(any(), null) } answers { persisted[firstArg<String>()] }
        every { preferences.getBoolean("paused", false) } returns false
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
