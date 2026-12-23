package com.profpay.wallet.presentation.ui.screens.wallet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.systemtrx.SystemTrxBackupMode
import com.profpay.feature.wallet.presentation.systemtrx.SystemTrxScreen
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SystemTrxTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var address by mutableStateOf("TDemoXgZpXTPkJYmaRRVKPeaYUV91cGyzY")
    private var balance by mutableStateOf(24_006_486.toBigInteger())
    private var dark by mutableStateOf(false)
    private var backupMode by mutableStateOf<SystemTrxBackupMode?>(null)
    private var busy by mutableStateOf(false)
    private val events = mutableListOf<String>()

    @Test
    fun bothThemesKeepLayoutAndUseTheFullAddress() {
        show()
        val elements = listOf(
            compose.onNodeWithText("Системный TRX"),
            compose.onNodeWithText("24,006486 TRX"),
            compose.onNodeWithText("TDemoXgZ…V91cGyzY"),
            compose.onNodeWithText("QR-код"),
            compose.onNodeWithText("Поделиться"),
            compose.onNodeWithText("История операций"),
            compose.onNodeWithText("Перевыпустить адрес"),
        )
        val light = elements.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        capture("light")

        compose.onNodeWithContentDescription("Скопировать адрес").performClick()
        compose.onNodeWithText("Поделиться").performClick()
        compose.runOnIdle { dark = true }
        assertEquals(light, elements.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot })
        capture("dark")

        compose.onNodeWithText("История операций").performClick()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle { assertEquals(listOf("copy:$address", "share:$address", "history", "back"), events) }
    }

    @Test
    fun qrEncodesTheDisplayedAddressAndCannotOutliveIt() {
        show()
        openCode()
        capture("qr", sheet = true)
        compose.onNodeWithText("Копировать").performClick()
        val original = address
        compose.runOnIdle { assertEquals(listOf("copy:$original"), events) }

        openCode()
        compose.runOnIdle { address = "TDemoAxdpXTPkJYmaRRVKPeaYUV91cGnKt" }
        compose.onNodeWithContentDescription("QR-код адреса").assertDoesNotExist()
        compose.onNodeWithContentDescription(original).assertDoesNotExist()
        compose.runOnIdle { dark = true }
        openCode()
        capture("qr-dark", sheet = true)

        compose.onNode(hasText("Поделиться") and hasAnyAncestor(isPopup())).performClick()
        compose.runOnIdle { assertEquals(listOf("copy:$original", "share:$address"), events) }
    }

    @Test
    fun replacingAddressNeedsExplicitConfirmationForTheSameAddress() {
        show()
        tapAboveNavigation("Перевыпустить адрес")
        compose.onNodeWithText("вы потеряете", substring = true).assertIsDisplayed()
        capture("reissue", sheet = true)
        compose.onNodeWithText("Отмена").performClick()

        tapAboveNavigation("Перевыпустить адрес")
        compose.runOnIdle { address = "TDemoAxdpXTPkJYmaRRVKPeaYUV91cGnKt" }
        compose.onNodeWithText("Продолжить").assertDoesNotExist()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        tapAboveNavigation("Перевыпустить адрес")
        compose.onNodeWithText("Продолжить").performClick()
        compose.onNodeWithText("Продолжить").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("reissue"), events) }
    }

    @Test
    fun missingAddressNeverOffersStaleActionsAndHelpIsStillAvailable() {
        show()
        compose.runOnIdle { address = "" }
        compose.onNodeWithText("QR-код").assertDoesNotExist()
        compose.onNodeWithText("Поделиться").assertDoesNotExist()
        compose.onNodeWithContentDescription("Скопировать адрес").assertDoesNotExist()
        compose.onNodeWithText("Перевыпустить адрес").assertDoesNotExist()
        compose.onNodeWithContentDescription("О системном TRX").performClick()
        compose.onNodeWithText("в сети TRON", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Понятно").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }
    }

    @Test
    fun compactScreenKeepsAllActionsAccessibleAndUpdatesSunAmounts() {
        balance = 1.toBigInteger()
        show(Modifier.size(320.dp, 600.dp))
        compose.onNodeWithText("0,000001 TRX").assertIsDisplayed()
        compose.runOnIdle { balance = 123_456_789_123_456L.toBigInteger() }
        compose.onNodeWithText("123 456 789,123456 TRX").assertIsDisplayed()
        capture("compact")
        compose.onNodeWithTag("wallet").performTouchInput { swipeUp(startY = height * 0.65f) }
        val reissue = compose.onNodeWithText("Перевыпустить адрес").assertIsDisplayed()
        val navigation = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot
        assertTrue(reissue.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        capture("compact-bottom")

        compose.onNodeWithText("История операций").performTouchInput { click() }
        compose.runOnIdle { assertEquals(listOf("history"), events) }
    }

    @Test
    fun largeFontKeepsBothActionsAlignedOnCompactScreens() {
        show(Modifier.size(320.dp, 600.dp), fontScale = 1.3f)
        val qr = compose.onNodeWithText("QR-код").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val share = compose.onNodeWithText("Поделиться").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(qr.height, share.height)
        capture("large-font")
    }

    @Test
    fun backupActionsKeepTheirPositionsAndRespectBusyState() {
        backupMode = SystemTrxBackupMode.Available
        show()
        compose.onNodeWithTag("wallet").performTouchInput { swipeUp() }

        val save = compose.onNodeWithText("Сохранить копию")
        val verify = compose.onNodeWithText("Проверить копию")
        val hint = compose.onNodeWithText("Храните их отдельно", substring = true)
        val rows = listOf(save, verify, hint)
        val light = rows.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        val navigation = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot

        assertTrue(light.last().bottom < navigation.top)
        compose.onNodeWithText("Создать новый адрес").assertDoesNotExist()
        capture("backup-light")

        save.performClick()
        verify.performClick()
        compose.runOnIdle {
            assertEquals(listOf("save", "open"), events)
            dark = true
        }

        assertEquals(light, rows.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot })
        capture("backup-dark")

        compose.runOnIdle { busy = true }
        save.assertIsNotEnabled()
        verify.assertIsNotEnabled()
    }

    @Test
    fun missingKeyKeepsHistoryAndRestoreAvailableAndNeverOffersReplacement() {
        backupMode = SystemTrxBackupMode.KeyUnavailable
        show(Modifier.size(320.dp, 600.dp), fontScale = 1.3f)

        tapAboveNavigation("История операций")
        compose.onNodeWithText("Перевыпустить адрес").assertDoesNotExist()
        compose.onNodeWithText("Ключ недоступен").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Сохранить копию").assertDoesNotExist()
        compose.onNodeWithText("Создать новый адрес").assertDoesNotExist()
        capture("backup-unavailable")
        tapAboveNavigation("Восстановить из файла")
        compose.runOnIdle { assertEquals(listOf("history", "open"), events) }
    }

    @Test
    fun creatingReserveNeedsConfirmationAndClosesIfAnAddressAppears() {
        val original = address
        address = ""
        backupMode = SystemTrxBackupMode.Missing
        show()

        val create = compose.onNodeWithText("Создать новый адрес")
        create.performClick()
        compose.onNodeWithText("Баланс старого адреса не перенесётся.").assertIsDisplayed()
        capture("backup-confirm", sheet = true)
        compose.onNodeWithText("Отмена").performClick()

        create.performClick()
        compose.runOnIdle {
            address = original
            backupMode = SystemTrxBackupMode.Available
        }
        compose.onNodeWithText("Создать").assertDoesNotExist()

        compose.runOnIdle {
            assertTrue(events.isEmpty())
            address = ""
            backupMode = SystemTrxBackupMode.Missing
        }
        create.performClick()
        compose.onNodeWithText("Создать").performClick()

        compose.runOnIdle { assertEquals(listOf("create"), events) }
    }

    private fun show(modifier: Modifier = Modifier, fontScale: Float = 1f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(modifier.testTag("wallet"), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(
                        LocalBottomPadding provides padding.calculateBottomPadding().value,
                        LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    ) {
                        CustomScaffoldWallet { bottomPadding ->
                            SystemTrxScreen(
                                address = address,
                                balanceSun = balance,
                                bottomPadding = bottomPadding.dp,
                                backupMode = backupMode,
                                backupEnabled = !busy,
                                onSaveBackup = { events += "save" },
                                onOpenBackup = { events += "open" },
                                onCreate = { events += "create" },
                                onHistory = { events += "history" },
                                onReissue = if (backupMode == SystemTrxBackupMode.KeyUnavailable) {
                                    null
                                } else {
                                    { events += "reissue" }
                                },
                                onCopy = { events += "copy:$it" },
                                onShare = { events += "share:$it" },
                                header = { actions ->
                                    CustomTopAppBar(
                                        title = stringResource(R.string.system_trx_title),
                                        goToBack = { events += "back" },
                                        actions = actions,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun tapAboveNavigation(label: String) {
        val row = compose.onNodeWithText(label).performScrollTo()
        val navigation = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot

        // Плавающая панель перекрывает нижнюю часть области, которую видит performScrollTo.
        if (row.fetchSemanticsNode().boundsInRoot.bottom >= navigation.top) {
            compose.onRoot().performTouchInput {
                swipeUp(startY = height * 0.65f, endY = height * 0.44f)
            }
        }

        assertTrue(row.fetchSemanticsNode().boundsInRoot.bottom < navigation.top)
        row.assertIsDisplayed().performTouchInput { click() }
    }

    private fun openCode() {
        compose.onNodeWithText("QR-код").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("QR-код адреса").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(address).assertIsDisplayed()

        val code = compose.onNodeWithContentDescription("QR-код адреса").captureToImage()
        val bitmap = code.asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        assertEquals(address, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text)
    }

    private fun capture(name: String, sheet: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val bitmap = if (sheet) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        } else {
            compose.onNodeWithTag("wallet").captureToImage().asAndroidBitmap()
        }
        File(compose.activity.cacheDir, "reserve-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
