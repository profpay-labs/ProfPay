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
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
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

    private fun service(
        context: Context,
        devices: ProfileProtectionRepository,
        documents: BackupDocuments,
        keyPresent: Boolean = true,
    ): WalletBackups {
        val crypto = mockk<CryptoManager> {
            every { hasKey(AUTO_BACKUP_ALIAS) } returns keyPresent
            every { encrypt(any(), any()) } answers { CipherData(ByteArray(12), secondArg()) }
            every { decrypt(any(), any(), any()) } answers { thirdArg() }
        }

        return WalletBackups(
            context = context,
            db = mockk(),
            store = mockk { coEvery { requireAccess() } returns Unit },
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
