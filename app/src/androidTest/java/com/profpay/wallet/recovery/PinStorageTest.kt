package com.profpay.wallet.recovery

import android.util.Base64
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.CryptoManager
import com.profpay.core.security.KeystoreCryptoManager
import com.profpay.core.security.pin.PinManagerImpl
import com.profpay.core.security.profile.ProfileHandoff
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.PinRetryAfter
import java.io.File
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinStorageTest {
    @Test
    fun admissionIsSingleUseAndBoundToTheDestination() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "${UUID.randomUUID()}.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val handoff = ProfileHandoff(store)

        try {
            val token = handoff.issue(WalletSpace.Secondary)
            assertFalse(handoff.consume(WalletSpace.Primary, token))
            assertFalse(handoff.consume(WalletSpace.Secondary, UUID.randomUUID().toString()))
            assertTrue(handoff.consume(WalletSpace.Secondary, token))
            assertFalse(handoff.consume(WalletSpace.Secondary, token))

            val missingTime = handoff.issue(WalletSpace.Primary)
            store.edit { it.remove(longPreferencesKey("profile_handoff_time")) }
            assertFalse(handoff.consume(WalletSpace.Primary, missingTime))

            val expired = handoff.issue(WalletSpace.Primary)
            store.edit { it[longPreferencesKey("profile_handoff_time")] = -60_000L }
            assertFalse(handoff.consume(WalletSpace.Primary, expired))
        } finally {
            scope.cancel()
            file.delete()
        }
    }

    @Test
    fun legacyPinSurvivesThrottlingAndStorageErrorsAreNotWrongPins() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val alias = UUID.randomUUID().toString()
        val file = File(context.cacheDir, "$alias.preferences_pb")
        val store = PreferenceDataStoreFactory.create(scope = scope) { file }
        val keystore = KeystoreCryptoManager()

        // Никогда не используем ключ входа установленного приложения в тестах.
        val isolated = object : CryptoManager by keystore {
            override fun encrypt(alias: String, plainText: ByteArray) = keystore.encrypt(file.name, plainText)

            override fun decrypt(alias: String, iv: ByteArray, cipherText: ByteArray) =
                keystore.decrypt(file.name, iv, cipherText)
        }
        val pin = List(4) { Random.nextInt(10) }.joinToString("")
        val wrong = pin.dropLast(1) + (pin.last().digitToInt() + 1) % 10

        try {
            val old = keystore.encrypt(file.name, pin.toByteArray())
            store.edit {
                it[stringPreferencesKey("pin_encrypted")] = Base64.encodeToString(old.iv + old.cipherText, Base64.NO_WRAP)
            }

            val manager = PinManagerImpl(store, isolated)
            assertTrue(manager.validatePin(pin))
            repeat(4) { assertFalse(manager.validatePin(wrong)) }
            val blocked = runCatching { manager.validatePin(wrong) }.exceptionOrNull()
            assertTrue(blocked is PinRetryAfter && blocked.seconds == 30)

            val reopened = PinManagerImpl(store, isolated)
            assertTrue(runCatching { reopened.validatePin(pin) }.exceptionOrNull() is PinRetryAfter)

            store.edit { it[longPreferencesKey("pin_retry_at")] = 0L }
            assertTrue(reopened.validatePin(pin))
            assertFalse(reopened.validatePin(wrong))

            reopened.savePin(wrong)
            assertTrue(reopened.validatePin(wrong))
            assertTrue(runCatching { reopened.configure(wrong) }.isFailure)
            assertFalse(reopened.enabled())

            reopened.configure(pin)
            assertTrue(reopened.enabled())
            assertFalse(reopened.validatePin(pin))
            assertEquals(PinMatch.Other, reopened.login(pin))
            assertEquals(PinMatch.Current, reopened.login(wrong))
            assertTrue(runCatching { reopened.savePin(pin) }.isFailure)

            reopened.disable()
            assertEquals(PinMatch.Denied, reopened.login(pin))
            assertFalse(reopened.reactivate(wrong))
            assertTrue(reopened.reactivate(pin))
            assertEquals(PinMatch.Other, reopened.login(pin))

            keystore.deleteKey(file.name)
            assertTrue(runCatching { reopened.validatePin(wrong) }.isFailure)
            assertTrue(reopened.hasPin())
        } finally {
            scope.cancel()
            keystore.deleteKey(file.name)
            file.delete()
        }
    }
}
