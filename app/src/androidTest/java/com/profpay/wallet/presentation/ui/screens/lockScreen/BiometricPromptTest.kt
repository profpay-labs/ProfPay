package com.profpay.wallet.presentation.ui.screens.lockScreen

import android.content.Context
import android.net.ConnectivityManager
import android.provider.Settings
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.security.biometric.BiometricLoginKey
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.feature.auth.presentation.SessionGate
import com.profpay.feature.auth.presentation.model.LockState
import com.profpay.feature.auth.presentation.unlock.LockScreen
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class BiometricPromptTest {
    @get:Rule val compose = createAndroidComposeRule<FragmentActivity>()

    @Test
    fun systemFingerprintUnlocksAfterRelockInBothThemes() {
        val options = InstrumentationRegistry.getArguments()
        val runId = options.getString("biometricRun")
        assumeTrue(runId != null)

        if (options.getString("offline") == "true") {
            val network = compose.activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            assertNull(network.activeNetwork)
        }

        val biometric = BiometricManager.from(compose.activity)
        assertEquals(
            BiometricManager.BIOMETRIC_SUCCESS,
            biometric.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG),
        )

        val store = BiometricTestPinStore()
        val lock = AppLockManager(store)
        val key = BiometricLoginKey()
        val model = testPinLockViewModel(store, lock, biometricKey = key, biometricEnabled = true)
        var dark by mutableStateOf(false)
        compose.runOnIdle { model.onForeground(0L, deviceUnlocked = true) }
        compose.waitUntil(5_000) { model.lockState.value == LockState.RequireUnlock }
        compose.runOnIdle { model.validatePin(TEST_PIN) }
        compose.waitUntil(5_000) { model.lockState.value == LockState.None }

        assertFalse(key.authenticate(checkNotNull(key.prepare())))
        compose.runOnIdle {
            model.onBackground(screenOff = true)
            model.onForeground(0L, deviceUnlocked = true)
        }

        compose.setContent {
            val state by model.lockState.collectAsStateWithLifecycle()
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                SessionGate(
                    unlocked = state == LockState.None,
                    challenge = {
                        LockScreen(toNavigate = {}, viewModel = model, biometricEnabled = true)
                    },
                ) {
                    Text("Сессия открыта")
                }
            }
        }

        Log.i("ProfPayBiometricTest", "$runId light")
        compose.waitUntil(20_000) { model.lockState.value == LockState.None }
        compose.onNodeWithText("Сессия открыта").assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(lock.isLocked.value)
            dark = true
            model.onBackground(screenOff = true)
            assertTrue(lock.isLocked.value)
            model.onForeground(0L, deviceUnlocked = true)
        }

        Log.i("ProfPayBiometricTest", "$runId dark")
        compose.waitUntil(20_000) { model.lockState.value == LockState.None }
        compose.onNodeWithText("Сессия открыта").assertIsDisplayed()
        assertFalse(lock.isLocked.value)

        if (options.getString("reenroll") == "true") {
            compose.runOnIdle { model.onBackground(screenOff = true) }
            Log.i("ProfPayBiometricTest", "$runId reenroll")
            compose.waitUntil(35_000) {
                Settings.Global.getString(compose.activity.contentResolver, "codex_${runId}_enrollment") == "complete"
            }
            assertNull(key.prepare())
            compose.runOnIdle { model.onForeground(0L, deviceUnlocked = true) }
            val hint = "Введите PIN-код, чтобы снова входить по биометрии."
            compose.waitUntil(5_000) { compose.onAllNodesWithText(hint).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(hint).assertIsDisplayed()
            assertTrue(lock.isLocked.value)

            compose.runOnIdle { model.validatePin(TEST_PIN) }
            compose.waitUntil(5_000) { model.lockState.value == LockState.None }
            assertFalse(key.authenticate(checkNotNull(key.prepare())))
        }

        compose.runOnIdle {
            model.requireNotificationPin()
            model.onForeground(0L, deviceUnlocked = true)
        }
        compose.waitUntil(5_000) { model.lockState.value == LockState.RequireUnlock }
        assertTrue(model.notificationPinOnly.value)
        assertTrue(lock.isLocked.value)
        compose.runOnIdle { model.validatePin(TEST_PIN) }
        compose.waitUntil(5_000) { model.lockState.value == LockState.None }
        assertFalse(model.notificationPinOnly.value)
    }
}

private const val TEST_PIN = "6284"

private class BiometricTestPinStore : PinManager {
    override suspend fun hasPin() = true

    override suspend fun savePin(pin: String): Unit = error("PIN не должен сохраняться")

    override suspend fun validatePin(pin: String) = pin == TEST_PIN

    override suspend fun login(pin: String) = if (pin == TEST_PIN) PinMatch.Current else PinMatch.Denied

    override suspend fun clearPin(): Unit = error("PIN не должен удаляться")
}
