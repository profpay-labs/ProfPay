package com.profpay.wallet.presentation.ui.screens.lockScreen

import android.util.Log
import androidx.biometric.BiometricManager
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.feature.auth.presentation.SessionGate
import com.profpay.feature.auth.presentation.model.LockState
import com.profpay.feature.auth.presentation.unlock.LockScreen
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class BiometricPromptTest {
    @get:Rule val compose = createAndroidComposeRule<FragmentActivity>()

    @Test
    fun systemFingerprintUnlocksAfterRelockInBothThemes() {
        val runId = InstrumentationRegistry.getArguments().getString("biometricRun")
        assumeTrue(runId != null)

        val biometric = BiometricManager.from(compose.activity)
        assertEquals(
            BiometricManager.BIOMETRIC_SUCCESS,
            biometric.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG),
        )

        val store = BiometricOnlyPinStore()
        val lock = AppLockManager(store)
        val model = testPinLockViewModel(store, lock)
        var dark by mutableStateOf(false)
        compose.runOnIdle { model.onForeground(0L, deviceUnlocked = true) }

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
    }
}

private class BiometricOnlyPinStore : PinManager {
    override suspend fun hasPin() = true

    override suspend fun savePin(pin: String): Unit = error("PIN не должен сохраняться")

    override suspend fun validatePin(pin: String): Boolean = error("PIN не должен проверяться")

    override suspend fun login(pin: String): PinMatch = error("PIN не должен проверяться")

    override suspend fun clearPin(): Unit = error("PIN не должен удаляться")
}
