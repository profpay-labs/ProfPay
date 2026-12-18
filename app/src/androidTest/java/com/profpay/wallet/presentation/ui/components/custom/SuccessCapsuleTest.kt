package com.profpay.wallet.presentation.ui.components.custom

import android.content.ClipData
import androidx.activity.ComponentActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.wallet.presentation.ui.connection.ConnectionHost
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SuccessCapsuleTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var mounted by mutableStateOf(true)
    private var showSheet by mutableStateOf(false)
    private lateinit var messages: WalletMessages
    private lateinit var scope: CoroutineScope
    private lateinit var clipboard: Clipboard

    @OptIn(ExperimentalMaterial3Api::class)
    private fun render() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                ConnectionHost(ConnectionState(), {}) {
                    if (mounted) {
                        WithWalletMessages { host ->
                            if (showSheet) {
                                ModalBottomSheet(onDismissRequest = { showSheet = false }) {
                                    Text("Детали сделки")
                                    SheetSuccessCapsule()
                                }
                            }

                            val currentScope = rememberCoroutineScope()
                            val currentClipboard = LocalClipboard.current
                            SideEffect {
                                messages = host
                                scope = currentScope
                                clipboard = currentClipboard
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun copiesWaitForPdfAndOnlyTheLatestConfirmationRemains() {
        render()
        var opened = 0
        var writes = 0
        val testClipboard = object : Clipboard by clipboard {
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                writes++
            }
        }

        compose.runOnIdle { messages.success("PDF сохранён") { opened++ } }
        compose.onNodeWithText("Открыть").assertIsDisplayed()

        compose.runOnIdle {
            scope.launch {
                val clip = ClipData.newPlainText("test", "example")
                messages.copy(testClipboard, clip, "Адрес скопирован")
                messages.copy(testClipboard, clip, "Хеш скопирован")
            }
        }
        compose.onNodeWithText("Открыть").performClick()
        compose.onNodeWithText("Хеш скопирован").assertIsDisplayed()
        assertEquals(2, writes)
        assertEquals(1, opened)

        compose.onNodeWithText("Хеш скопирован").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Хеш скопирован").assertDoesNotExist()
        compose.onNodeWithText("Адрес скопирован").assertDoesNotExist()
    }

    @Test
    fun copyInModalIsDisplayedBelowTheSheetTitleOnlyOnce() {
        showSheet = true
        render()
        compose.onNodeWithText("Детали сделки").assertIsDisplayed()
        compose.runOnIdle { messages.success("Скопировано") }

        val title = compose.onNodeWithText("Детали сделки").fetchSemanticsNode().boundsInWindow
        val notice = compose.onNodeWithText("Скопировано").assertIsDisplayed()
        assertTrue(notice.fetchSemanticsNode().boundsInWindow.top >= title.bottom)
        notice.performClick()
        compose.onNodeWithText("Скопировано").assertDoesNotExist()
        compose.onNodeWithText("Детали сделки").assertIsDisplayed()
    }

    @Test
    fun deniedCopyShowsErrorWithoutSuccess() {
        render()
        val denied = object : Clipboard by clipboard {
            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                throw SecurityException()
            }
        }
        compose.runOnIdle {
            scope.launch { messages.copy(denied, ClipData.newPlainText("test", "example"), "Скопировано") }
        }
        compose.onNodeWithText("Не удалось скопировать").assertIsDisplayed()
        compose.onNodeWithText("Скопировано").assertDoesNotExist()
    }

    @Test
    fun leavingScreenDiscardsVisibleAndQueuedMessages() {
        render()
        var opened = 0
        compose.runOnIdle {
            messages.success("PDF сохранён") { opened++ }
            messages.success("Запрос AML отправлен")
        }
        compose.onNodeWithText("Открыть").assertIsDisplayed()
        compose.runOnIdle { mounted = false }
        compose.onNodeWithText("PDF сохранён").assertDoesNotExist()
        compose.onNodeWithText("Запрос AML отправлен").assertDoesNotExist()
        assertEquals(0, opened)
    }

    @Test
    fun timeoutDoesNotOpenDocument() {
        render()
        var opened = 0
        compose.runOnIdle { messages.success("PDF сохранён") { opened++ } }
        compose.onNodeWithText("PDF сохранён").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(6_000)
        compose.onNodeWithText("PDF сохранён").assertDoesNotExist()
        assertEquals(0, opened)
    }
}
