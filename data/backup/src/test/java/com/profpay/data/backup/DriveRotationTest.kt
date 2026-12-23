package com.profpay.data.backup

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.room.InvalidationTracker
import com.profpay.core.common.WalletSpace
import com.profpay.core.crypto.WalletFile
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
import com.profpay.domain.wallet.model.BackupInventory
import com.profpay.domain.wallet.model.BackupItem
import com.profpay.core.security.lock.WalletSession
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DriveRotationTest {
    private val session = WalletSession(ActiveWalletManager.Selection(1L), mockk())
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    @BeforeEach
    fun mockAndroid() {
        mockkObject(WalletSpace.Companion)
        mockkStatic(Uri::class, Log::class)
        every { WalletSpace.current } returns WalletSpace.Primary
        every { Log.w("WalletBackups", any<String>()) } returns 0
    }

    @AfterEach
    fun restoreAndroid() {
        unmockkStatic(Uri::class, Log::class)
        unmockkObject(WalletSpace.Companion)
    }

    @Test
    fun rotationResumesAnInterruptedWriteAndRetriesRegistrationWithTheSameId() = runTest {
        val drive = RotationFixture(StandardTestDispatcher(testScheduler))
        drive.interruptWrite = true
        val initial = async { runCatching { drive.restart().observe(session) } }
        assertInstanceOf(IOException::class.java, initial.await().exceptionOrNull())

        val pending = checkNotNull(drive.schedule().pending)
        val expected = decoder.decode(checkNotNull(pending.encryptedFile))
        val partial = drive.files.getValue(drive.target)
        assertTrue(WalletFile.isIncompleteCopyOf(partial, expected))
        assertEquals(1, drive.writes.size)
        assertTrue(drive.requests.isEmpty())
        assertTrue(drive.revoked.isEmpty())

        drive.lostResponses = 2
        val resumed = async { runCatching { drive.restart().observe(session) } }
        advanceTimeBy(1_000)
        runCurrent()

        assertInstanceOf(NetworkError.TimeoutError::class.java, resumed.await().exceptionOrNull())
        assertArrayEquals(expected, drive.files.getValue(drive.target))
        assertEquals(pending, drive.schedule().pending)
        assertEquals(List(2) { pending.registration.id }, drive.requests.map { it.id })
        assertTrue(drive.revoked.isEmpty())

        val restarted = backgroundScope.async { drive.restart().observe(session) }
        runCurrent()

        val completed = drive.schedule()
        assertNull(completed.pending)
        assertEquals(pending.registration.id, completed.versions.last().backupId)
        assertEquals(drive.originalVersions.drop(1), completed.versions.dropLast(1))
        assertEquals(List(3) { drive.requests.first() }, drive.requests)
        assertEquals(List(3) { pending.registration.id }, drive.requests.map { it.id })
        assertEquals(listOf(drive.originalVersions.first().backupId), drive.revoked)
        assertEquals(2, drive.writes.size)
        drive.writes.forEach { assertArrayEquals(expected, it) }
        drive.assertOtherFilesUntouched()
        coVerify(exactly = 1) { drive.store.snapshot(any(), any(), session) }
        restarted.cancel()
    }

    @Test
    fun anExternallyChangedOrAmbiguousFileIsLeftIntact() = runTest {
        val manualEdit = "ручная правка".repeat(4).encodeToByteArray()
        for (replacement in listOf(byteArrayOf(), manualEdit, null)) {
            val drive = RotationFixture(StandardTestDispatcher(testScheduler))
            drive.interruptWrite = true
            val initial = async { runCatching { drive.restart().observe(session) } }
            assertInstanceOf(IOException::class.java, initial.await().exceptionOrNull())
            val pending = drive.schedule().pending
            val changed = replacement ?: drive.originalFile.copyOf(20)
            drive.files[drive.target] = changed.copyOf()

            val restarted = backgroundScope.async { drive.restart().observe(session) }
            runCurrent()

            assertArrayEquals(changed, drive.files.getValue(drive.target))
            assertEquals(1, drive.writes.size)
            assertEquals(pending, drive.schedule().pending)
            assertTrue(drive.paused)
            assertTrue(drive.requests.isEmpty())
            assertTrue(drive.revoked.isEmpty())
            drive.assertOtherFilesUntouched()
            restarted.cancel()
            runCurrent()
        }
    }

    private inner class RotationFixture(private val io: CoroutineDispatcher) {
        private val owner = 15L
        private val root = "T" + "A".repeat(33)
        private val targets = List(3) { index ->
            val path = "content://drive/auto-$index"
            val uri = mockk<Uri>()
            every { uri.toString() } returns path
            every { Uri.parse(path) } returns uri

            uri
        }
        val target = targets.first()
        private val originalFiles = linkedMapOf<Uri, ByteArray>()
        val originalFile: ByteArray get() = originalFiles.getValue(target)
        val files: MutableMap<Uri, ByteArray>
        val originalVersions: List<DriveVersion>

        private val values = mutableMapOf<String, Any>()
        val paused: Boolean get() = values["paused"] == true
        val writes = mutableListOf<ByteArray>()
        val requests = mutableListOf<BackupRegistration>()
        val revoked = mutableListOf<String>()
        var interruptWrite = false
        var lostResponses = 0

        init {
            val password = UUID.randomUUID().toString().toCharArray()
            val protected = try {
                WalletFile.derive(password).use { key ->
                    targets.forEach { uri -> originalFiles[uri] = key.encrypt(uri.toString().encodeToByteArray()) }

                    key.wrap(::pack)
                }
            } finally {
                password.fill('\u0000')
            }

            files = originalFiles.mapValues { (_, bytes) -> bytes.copyOf() }.toMutableMap()
            originalVersions = targets.mapIndexed { index, uri ->
                DriveVersion(uri.toString(), fingerprint(originalFiles.getValue(uri)), "original-$index")
            }
            val schedule = DriveSchedule(owner, setOf(root), null, "previous-revision", protected, originalVersions)
            values["schedule"] = pack(Json.encodeToString(schedule).encodeToByteArray())
        }

        private val prefs = mockk<SharedPreferences> {
            every { contains(any()) } answers { values.containsKey(firstArg()) }
            every { getString(any(), null) } answers { values[firstArg<String>()] as String? }
            every { getBoolean("paused", false) } answers { paused }
            every { edit() } answers { editor() }
        }
        private val context = mockk<Context> {
            every { getSharedPreferences("wallet_copies", Context.MODE_PRIVATE) } returns prefs
        }
        val store = mockk<WalletBackupStore> {
            coEvery { requireAccess(session) } returns Unit
            coEvery { inventory(session) } returns BackupInventory(listOf(BackupItem(root, "Updated", 7)), null)
            coEvery { snapshot(setOf(root), null, session) } answers {
                val entry = WalletEntry("Updated", root, ByteArray(16), (1..6).toList(), emptyList())

                WalletArchive(owner, listOf(entry), null)
            }
        }
        private val crypto = mockk<CryptoManager> {
            every { hasKey(AUTO_BACKUP_ALIAS) } returns true
            every { encrypt(any(), any()) } answers { CipherData(ByteArray(12), secondArg()) }
            every { decrypt(any(), any(), any()) } answers { thirdArg() }
        }

        private val published = originalVersions.associate {
            it.backupId to BackupInfo(it.backupId, "DRIVE", 1, false, 1, false)
        }.toMutableMap()
        private val deviceHistory get() = BackupHistory(published.values.toList(), emptyList())
        private val devices = mockk<ProfileProtectionRepository> {
            coEvery { listBackups() } answers { deviceHistory }
            coEvery { registerBackup(any()) } answers {
                val request = firstArg<BackupRegistration>()
                requests += request
                published[request.id] = BackupInfo(request.id, "DRIVE", 1, false, 2, false)
                if (lostResponses > 0) {
                    lostResponses--
                    throw NetworkError.TimeoutError(IOException("test timeout"))
                }

                deviceHistory
            }
            coEvery { revokeBackup(any()) } answers {
                val id = firstArg<String>()
                revoked += id
                published[id] = published.getValue(id).copy(revoked = true)

                deviceHistory
            }
        }

        private val documents = mockk<BackupDocuments> {
            every { isDrive(any()) } returns true
            every { hasAccess(any()) } returns true
            every { read(any()) } answers { files.getValue(firstArg()).copyOf() }
            every { fingerprint(any()) } answers { this@RotationFixture.fingerprint(firstArg()) }
            every { write(any(), any(), any()) } answers {
                val uri = firstArg<Uri>()
                val bytes = secondArg<ByteArray>()
                assertEquals(target, uri)
                assertEquals(this@RotationFixture.fingerprint(files.getValue(uri)), thirdArg())
                val record = checkNotNull(schedule().pending)
                assertArrayEquals(bytes, decoder.decode(checkNotNull(record.encryptedFile)))
                writes += bytes.copyOf()

                if (interruptWrite) {
                    interruptWrite = false
                    files[uri] = bytes.copyOf(bytes.size / 2)
                    throw IOException("Drive disconnected during the write")
                }

                files[uri] = bytes.copyOf()
            }
        }

        fun restart(): WalletBackups {
            val changes = MutableStateFlow(setOf("wallet_profile"))
            val tracker = mockk<InvalidationTracker> {
                every { createFlow("wallet_profile", "addresses", "central_address") } returns changes
            }
            val db = mockk<AppDatabase> { every { invalidationTracker } returns tracker }

            return WalletBackups(
                context, db, store, mockk { coEvery { getUserId() } returns owner }, devices,
                mockk(), documents, crypto, io,
            )
        }

        fun schedule(): DriveSchedule {
            val encoded = values.getValue("schedule") as String
            val wrapped = decoder.decode(encoded)

            return Json.decodeFromString(wrapped.decodeToString(startIndex = 12))
        }

        fun assertOtherFilesUntouched() {
            targets.drop(1).forEach { uri -> assertArrayEquals(originalFiles.getValue(uri), files.getValue(uri)) }
        }

        private fun editor(): SharedPreferences.Editor {
            val changes = mutableMapOf<String, Any?>()
            val editor = mockk<SharedPreferences.Editor>()
            every { editor.putString(any(), any()) } answers {
                changes[firstArg()] = secondArg()
                editor
            }
            every { editor.putBoolean(any(), any()) } answers {
                changes[firstArg()] = secondArg<Boolean>()
                editor
            }
            every { editor.remove(any()) } answers {
                changes[firstArg()] = null
                editor
            }
            every { editor.commit() } answers {
                apply(changes)
                true
            }
            every { editor.apply() } answers { apply(changes) }

            return editor
        }

        private fun apply(changes: Map<String, Any?>) {
            for ((key, value) in changes) {
                if (value == null) values.remove(key) else values[key] = value
            }
        }

        private fun pack(bytes: ByteArray): String = encoder.encodeToString(ByteArray(12) + bytes)

        private fun fingerprint(bytes: ByteArray): String =
            encoder.encodeToString(MessageDigest.getInstance("SHA-256").digest(bytes))
    }
}
