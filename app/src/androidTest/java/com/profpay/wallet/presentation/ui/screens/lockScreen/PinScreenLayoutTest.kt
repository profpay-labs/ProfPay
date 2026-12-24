package com.profpay.wallet.presentation.ui.screens.lockScreen

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.feature.auth.presentation.SessionGate
import com.profpay.feature.auth.presentation.components.PinScreenLayout
import com.profpay.feature.auth.presentation.model.LockState
import com.profpay.feature.auth.presentation.setup.CreateLockScreen
import com.profpay.feature.auth.presentation.unlock.LockScreen
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class PinScreenLayoutTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lightPrism() = checkLayout(dark = false)

    @Test
    fun darkPrism() = checkLayout(dark = true)

    private fun checkLayout(dark: Boolean) {
        var bottomInset = 0
        var biometricRequests = 0

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val inset = WindowInsets.navigationBars.getBottom(LocalDensity.current)
                SideEffect { bottomInset = inset }

                var count by remember { mutableIntStateOf(0) }
                PinScreenLayout(
                    prompt = "Введите\nPIN-код",
                    enteredDigits = count,
                    snackbarHostState = remember { SnackbarHostState() },
                    onDigit = { count++ },
                    onDelete = { count-- },
                    onBiometric = { biometricRequests++ },
                )
            }
        }

        val delete = compose.onNodeWithContentDescription("Стереть последнюю цифру")
        delete.assertIsNotEnabled()
        val keys = (0..9).map { compose.onNodeWithText(it.toString()).assertIsDisplayed() }
        keys[1].performClick()
        keys[0].performClick()
        compose.onNodeWithContentDescription("Заполнено 2 из 4").assertIsDisplayed()

        val zero = keys[0].fetchSemanticsNode().boundsInRoot
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        assertTrue(zero.bottom <= bitmap.height - bottomInset)
        val pixel = bitmap.getPixel(bitmap.width / 4, bitmap.height - maxOf(1, bottomInset / 2))
        assertTrue(if (dark) Color.green(pixel) > Color.red(pixel) else Color.blue(pixel) > Color.red(pixel))
        capture(if (dark) "pin-dark" else "pin-light", bitmap)

        delete.performClick()
        compose.onNodeWithContentDescription("Заполнено 1 из 4").assertIsDisplayed()
        compose.onNodeWithContentDescription("Войти по биометрии").performClick()
        compose.runOnIdle { assertEquals(1, biometricRequests) }
    }

    @Test
    fun firstBarFadesInAndBackOut() {
        var count by mutableIntStateOf(0)
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                PinScreenLayout(
                    prompt = "Введите\nPIN-код",
                    enteredDigits = count,
                    snackbarHostState = remember { SnackbarHostState() },
                    onDigit = { count++ },
                    onDelete = { count-- },
                )
            }
        }

        fun brightness(): Int {
            val indicator = compose.onNodeWithContentDescription("Заполнено $count из 4")
            val image = indicator.captureToImage().asAndroidBitmap()
            return Color.red(image.getPixel(image.width / 10, image.height / 2))
        }

        val empty = brightness()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("1").performClick()
        compose.mainClock.advanceTimeBy(80)
        val filling = brightness()
        compose.mainClock.advanceTimeBy(180)
        val full = brightness()

        compose.onNodeWithContentDescription("Стереть последнюю цифру").performClick()
        compose.mainClock.advanceTimeBy(80)
        val clearing = brightness()
        compose.mainClock.advanceTimeBy(180)
        assertTrue(empty < filling && filling < full)
        assertTrue(empty < clearing && clearing < full)
        assertEquals(empty, brightness())
    }

    @Test
    fun creationAllowsEditingFirstEntryAndRetryingConfirmation() {
        val store = MemoryPinManager()
        val lock = AppLockManager(store)
        val viewModel = testPinLockViewModel(store, lock)
        compose.runOnIdle { viewModel.onForeground(0L, deviceUnlocked = true) }
        var completed = 0

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                CreateLockScreen(toNavigate = { completed++ }, viewModel = viewModel)
            }
        }

        compose.onNodeWithContentDescription("Войти по биометрии").assertDoesNotExist()
        compose.onNodeWithText("Создайте\nPIN-код").assertIsDisplayed()
        capture("pin-create")

        val digits = List(4) { Random.nextInt(10) }
        val progress = compose.onNodeWithContentDescription("Заполнено 0 из 4")
        val initialPosition = progress.fetchSemanticsNode().boundsInRoot

        enter(digits)
        compose.onNodeWithText("Повторите\nPIN-код").assertIsDisplayed()
        assertEquals(initialPosition, progress.fetchSemanticsNode().boundsInRoot)
        capture("pin-repeat")
        compose.onNodeWithContentDescription("Стереть последнюю цифру").performClick()
        compose.onNodeWithContentDescription("Заполнено 3 из 4").assertIsDisplayed()

        enter(digits.takeLast(1))
        enter(digits.dropLast(1) + (digits.last() + 1) % 10)
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithContentDescription("Ошибка ввода PIN-кода").assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(lock.isLocked.value)
            assertFalse(store.saved)
        }

        enter(digits)
        compose.mainClock.advanceTimeBy(320)
        compose.runOnIdle {
            assertEquals(1, completed)
            assertFalse(lock.isLocked.value)
            assertTrue(store.saved)
        }
    }

    @Test
    fun changingPinRequiresTheCurrentPinAndOnlyTheNewPinUnlocksAfterRelock() {
        val original = List(4) { Random.nextInt(10) }
        val replacement = original.dropLast(1) + (original.last() + 1) % 10
        val store = MemoryPinManager(original.joinToString(""))
        val lock = AppLockManager(store)
        val currentPin = testPinLockViewModel(store, lock)
        val newPin = testPinLockViewModel(store, lock)
        val unlock = testPinLockViewModel(store, lock)
        var verified by mutableStateOf(false)
        var changed by mutableStateOf(false)
        var relocked by mutableStateOf(false)
        var unlocked = false

        compose.runOnIdle { lock.unlock() }
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, true) {
                when {
                    relocked -> LockScreen(toNavigate = { unlocked = true }, viewModel = unlock)
                    changed -> Text("PIN-код изменён")
                    verified -> CreateLockScreen(toNavigate = { changed = true }, viewModel = newPin, goingBack = true)
                    else -> LockScreen(toNavigate = { verified = true }, viewModel = currentPin, goingBack = true)
                }
            }
        }

        compose.onNodeWithText("Текущий\nPIN-код").assertIsDisplayed()
        enter(replacement)
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithContentDescription("Ошибка ввода PIN-кода").assertIsDisplayed()

        enter(original)
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithText("Новый\nPIN-код").assertIsDisplayed()

        enter(replacement)
        enter(replacement)
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithText("PIN-код изменён").assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(lock.isLocked.value)
            unlock.onBackground(screenOff = true)
            unlock.onForeground(0L, deviceUnlocked = true)
            relocked = true
        }

        enter(original)
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithContentDescription("Ошибка ввода PIN-кода").assertIsDisplayed()
        compose.runOnIdle { assertTrue(lock.isLocked.value) }

        enter(replacement)
        compose.mainClock.advanceTimeBy(320)
        compose.runOnIdle {
            assertTrue(unlocked)
            assertFalse(lock.isLocked.value)
        }
    }

    @Test
    fun incorrectPinStaysLockedAndRetrySucceedsOnce() {
        val digits = List(4) { Random.nextInt(10) }
        val store = MemoryPinManager(digits.joinToString(""))
        val lock = AppLockManager(store)
        val viewModel = testPinLockViewModel(store, lock)
        compose.runOnIdle { viewModel.onForeground(0L, deviceUnlocked = true) }
        var completed = 0

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, true) {
                LockScreen(toNavigate = { completed++ }, viewModel = viewModel)
            }
        }

        enter(digits.dropLast(1) + (digits.last() + 1) % 10)
        compose.mainClock.advanceTimeBy(320)
        compose.onNodeWithContentDescription("Ошибка ввода PIN-кода").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(0, completed)
            assertTrue(lock.isLocked.value)
        }

        enter(digits)
        compose.mainClock.advanceTimeBy(320)
        compose.runOnIdle {
            assertEquals(1, completed)
            assertFalse(lock.isLocked.value)
        }
    }

    @Test
    fun unlockingKeepsTheSameScreenAndLocalState() {
        val digits = List(4) { Random.nextInt(10) }
        val store = MemoryPinManager(digits.joinToString(""))
        val lock = AppLockManager(store)
        val model = testPinLockViewModel(store, lock)
        var mounted = 0

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                val state by model.lockState.collectAsStateWithLifecycle()
                SessionGate(
                    unlocked = state == LockState.None,
                    challenge = { LockScreen(toNavigate = {}, viewModel = model) },
                ) {
                    val instance = remember { ++mounted }
                    Text("Шаг подтверждения $instance")
                }
            }
        }

        compose.runOnIdle {
            assertEquals(0, mounted)
            model.onForeground(0L, deviceUnlocked = true)
        }
        enter(digits)
        compose.mainClock.advanceTimeBy(350)
        compose.onNodeWithText("Шаг подтверждения 1").assertIsDisplayed()

        compose.runOnIdle {
            model.onBackground()
            model.onForeground(2_000L, deviceUnlocked = true)
        }
        compose.onNodeWithText("Введите\nPIN-код").assertIsDisplayed()

        compose.onNodeWithText("Шаг подтверждения 1").assertDoesNotExist()
        enter(digits)
        compose.mainClock.advanceTimeBy(350)

        compose.onNodeWithText("Шаг подтверждения 1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, mounted) }
    }

    @Test
    fun cancelledDocumentResultArrivesBeforeResumeAndUnlocksOnlyOnce() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val host = compose.activity
        val lock = AppLockManager(MemoryPinManager())
        val stopped = CountDownLatch(1)
        val resumed = CountDownLatch(1)
        lock.unlock()

        // Вторая Activity заменяет проводник. Android сам доставляет отмену и события жизненного цикла.
        val monitor = instrumentation.addMonitor(ComponentActivity::class.java.name, null, false)
        try {
            instrumentation.runOnMainSync {
                host.lifecycle.addObserver(object : DefaultLifecycleObserver {
                    override fun onStop(owner: LifecycleOwner) {
                        lock.onBackground()
                        stopped.countDown()
                    }

                    override fun onResume(owner: LifecycleOwner) {
                        lock.onForeground(SystemClock.elapsedRealtime(), deviceUnlocked = true)
                        if (stopped.count == 0L) resumed.countDown()
                    }
                })

                val contract = ActivityResultContracts.StartActivityForResult()
                val document = checkNotNull(lock.beginDocumentReturn(SystemClock.elapsedRealtime()) { true })
                val launcher = host.activityResultRegistry.register("pick", contract) { lock.documentReturned(document) }

                launcher.launch(Intent(host, ComponentActivity::class.java))
            }

            val selection = checkNotNull(monitor.waitForActivityWithTimeout(10_000))
            assertTrue(stopped.await(10, TimeUnit.SECONDS))
            assertTrue(lock.isLocked.value)

            instrumentation.runOnMainSync { selection.finish() }
            assertTrue(resumed.await(10, TimeUnit.SECONDS))
            assertFalse(lock.isLocked.value)

            instrumentation.runOnMainSync {
                lock.onBackground()
                lock.onForeground(SystemClock.elapsedRealtime(), deviceUnlocked = true)
                assertTrue(lock.isLocked.value)
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    private fun enter(digits: List<Int>) {
        digits.forEach { compose.onNodeWithText(it.toString()).performClick() }
    }

    private fun capture(name: String, bitmap: Bitmap? = null) {
        if (InstrumentationRegistry.getArguments().getString("capturePin") != "true") return

        val image = bitmap ?: compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private class MemoryPinManager(
        private var code: String? = null,
    ) : PinManager {
        val saved get() = code != null

        override suspend fun hasPin() = saved

        override suspend fun savePin(pin: String) { code = pin }

        override suspend fun validatePin(pin: String) = pin == code

        override suspend fun login(pin: String) = if (pin == code) PinMatch.Current else PinMatch.Denied

        override suspend fun clearPin() { code = null }
    }
}
