package com.profpay.core.security

import android.net.Uri
import android.os.Bundle
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.di.DataStoreModule
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.security.profile.ProfileHandoff
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.PinRetryAfter
import java.io.File
import java.util.Base64
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessStorageCompatibilityTest {
    @Test
    fun legacyPinsAndAttemptCounterAreSharedWithTheHiddenProcess() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val fixture = UUID.randomUUID().toString()
        val scopedContext = accessTestContext(context, fixture)
        val provider = Uri.parse("content://${context.packageName}.access-test")
        val crypto = KeystoreCryptoManager()
        assertFalse(crypto.hasKey(PRIMARY_ALIAS))
        assertFalse(crypto.hasKey(SECONDARY_ALIAS))

        val main = Random.nextInt(1_000, 9_998)
        val primaryPin = main.toString()
        val secondaryPin = (main + 1).toString()
        val wrongPin = (main + 2).toString()
        val retryAt = System.currentTimeMillis() + 60_000L

        try {
            val legacyJob = SupervisorJob()
            try {
                val legacy = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + legacyJob)) {
                    File(scopedContext.filesDir, "secure_prefs.preferences_pb")
                }

                legacy.edit {
                    it[stringPreferencesKey("pin_encrypted")] = encrypted(crypto, PRIMARY_ALIAS, primaryPin)
                    it[stringPreferencesKey("secondary_pin_encrypted")] = encrypted(crypto, SECONDARY_ALIAS, secondaryPin)
                    it[booleanPreferencesKey("secondary_enabled")] = true
                    it[intPreferencesKey("pin_failures")] = 4
                    it[longPreferencesKey("pin_retry_at")] = retryAt
                }
            } finally {
                legacyJob.cancelAndJoin()
            }

            val access = DataStoreModule.access(scopedContext)
            assertSame(access, DataStoreModule.provideDataStore(scopedContext, access))
            val pins = PinManagerImpl(access, crypto)
            assertTrue(pins.hasPin())
            assertTrue(pins.enabled())
            assertEquals(4, access.data.first()[intPreferencesKey("pin_failures")])
            assertEquals(retryAt, access.data.first()[longPreferencesKey("pin_retry_at")])
            assertTrue(runCatching { pins.login(primaryPin) }.exceptionOrNull() is PinRetryAfter)

            access.edit { it[longPreferencesKey("pin_retry_at")] = 0L }
            assertTrue(runCatching { pins.login(wrongPin) }.exceptionOrNull() is PinRetryAfter)

            val blocked = checkNotNull(context.contentResolver.call(provider, "throttle", fixture, Bundle().apply {
                putString("pin", secondaryPin)
            }))
            assertTrue(blocked.getBoolean("blocked"))
            assertEquals(5, blocked.getInt("failures"))

            // В тесте истекает только интервал ожидания, содержимое PIN и накопленный счётчик остаются прежними.
            access.edit { it[longPreferencesKey("pin_retry_at")] = 0L }
            assertEquals(PinMatch.Current, pins.login(primaryPin))
            assertEquals(PinMatch.Other, pins.login(secondaryPin))

            val ticket = ProfileHandoff(access).issue(WalletSpace.Secondary)
            val admitted = checkNotNull(context.contentResolver.call(provider, "unlock", fixture, Bundle().apply {
                putString("pin", secondaryPin)
                putString("ticket", ticket)
            }))
            assertTrue(admitted.getBoolean("accepted"))
            assertFalse(admitted.getBoolean("reused"))
            assertTrue(admitted.getBoolean("currentPin"))
            assertTrue(admitted.getBoolean("privateSpace"))
            assertTrue(File(scopedContext.filesDir, "secondary_secure_prefs.preferences_pb").isFile)
            assertNull(access.data.first()[stringPreferencesKey("test_space")])
        } finally {
            crypto.deleteKey(PRIMARY_ALIAS)
            crypto.deleteKey(SECONDARY_ALIAS)
            scopedContext.filesDir.deleteRecursively()
        }
    }

    private fun encrypted(crypto: CryptoManager, alias: String, pin: String): String {
        val bytes = pin.encodeToByteArray()

        return try {
            val data = crypto.encrypt(alias, bytes)
            Base64.getEncoder().encodeToString(data.iv + data.cipherText)
        } finally {
            bytes.fill(0)
        }
    }

    private companion object {
        const val PRIMARY_ALIAS = "pin_encryption_key"
        const val SECONDARY_ALIAS = "secondary_pin_key"
    }
}
