package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.activeCellAddresses
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class RecoveryConfirmationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var phase by mutableStateOf<WalletCreationState>(WalletCreationState.Ready)
    private var submissions = 0
    private var backs = 0
    private val addresses = (0..6).associateWith { "TCell${it + 1}sampleAddressForTestOnly00Test${it + 1}" }
    private val details get() = compose.onNodeWithContentDescription("Сверить адреса кошелька")

    @Test
    fun bothThemesKeepTheSameLayoutAndAddressReviewDoesNotSubmit() {
        show()
        compose.onNodeWithText("2 из 2").assertIsDisplayed()
        compose.onNodeWithText("Кошелёк найден").assertIsDisplayed()
        val bounds = details.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        capture("light")

        details.performClick()
        compose.onNodeWithText("Адреса кошелька").assertIsDisplayed()
        compose.onNodeWithText("Главная").assertIsDisplayed()

        for (index in 1..7) {
            compose.onNodeWithContentDescription("Сота № $index").assertExists()
        }

        capture("addresses", sheet = true)
        compose.onNodeWithText("Готово").performScrollTo().performClick()

        compose.runOnIdle { dark = true }
        assertEquals(bounds, details.fetchSemanticsNode().boundsInRoot)
        capture("dark")

        details.performClick()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle {
            assertEquals(0, submissions)
            assertEquals(0, backs)
        }
    }

    @Test
    fun onlyACompleteSwipeSubmitsAndSavingLocksActions() {
        dark = true
        show()

        val slider = compose.onNodeWithContentDescription("Восстановить кошелёк")
        slider.performTouchInput {
            click()
            swipe(Offset(centerY, centerY), center)
            swipe(center, centerRight)
        }
        compose.runOnIdle { assertEquals(0, submissions) }

        slider.performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }

        compose.onNodeWithText("Восстанавливаем…").assertIsDisplayed()
        details.assertIsNotEnabled()
        compose.onNodeWithContentDescription("Назад").assertIsNotEnabled()
        slider.assertDoesNotExist()
        capture("saving")

        compose.runOnIdle { phase = WalletCreationState.Saved(needsSelection = false) }
        compose.onNodeWithText("Доступ восстановлен").assertIsDisplayed()
        compose.onNodeWithText("Готово").assertIsDisplayed()
        capture("saved")
        compose.runOnIdle { assertEquals(1, submissions) }
    }

    @Test
    fun compactImportHasAccessibleConfirmationAndOnlyReturnsToInputAfterFailure() {
        show(local = false, modifier = Modifier.size(320.dp, 600.dp), bottom = 96f)
        val button = compose.onNodeWithContentDescription("Добавить кошелёк")
        compose.onNodeWithText("Фраза проверена").assertIsDisplayed()
        assertTrue(button.fetchSemanticsNode().boundsInRoot.bottom <= with(compose.density) { 504.dp.toPx() })
        capture("compact")

        button.performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Добавляем…").assertIsDisplayed()

        compose.runOnIdle {
            phase = WalletCreationState.Failed("Не удалось восстановить кошелёк", "Вернитесь к вводу seed-фразы и повторите попытку.")
        }

        compose.onNodeWithText("Не удалось восстановить кошелёк").assertIsDisplayed()
        capture("error", sheet = true)

        compose.onNodeWithText("Вернуться к вводу").performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(1, submissions)
        }
    }

    @Test
    fun importShowsActualSlotsAndKeepsArchivedRecordsOutOfTheList() {
        val data = RecoveredAddressData(
            entropy = byteArrayOf(),
            addresses = listOf(
                RecoveredAddressData.AddressInfo(addresses.getValue(4), "", 4, 17),
                RecoveredAddressData.AddressInfo("archived", "", -1, 4),
                RecoveredAddressData.AddressInfo(addresses.getValue(0), "", 0, 0),
            ),
        )
        val cells = RecoveryResult.Success.Import(data, null).activeCellAddresses()
        assertEquals(listOf(0, 4), cells.keys.toList())
        assertEquals(addresses.getValue(4), cells[4])

        show(local = false, cells = cells)
        details.performClick()
        compose.onNodeWithContentDescription("Сота № 5").assertIsDisplayed()
        compose.onNodeWithContentDescription("Сота № 2").assertDoesNotExist()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.onNodeWithContentDescription("Добавить кошелёк").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { phase = WalletCreationState.Saved(needsSelection = true) }
        compose.onNodeWithText("Кошелёк добавлен").assertIsDisplayed()
        compose.onNodeWithText("Выберите его в списке кошельков.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, submissions) }
    }

    @Test
    fun missingRecoveryCannotBeSubmitted() {
        show(local = false, cells = emptyMap())
        compose.onNodeWithText("Для восстановления введите seed-фразу заново.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Добавить кошелёк").assertIsNotEnabled()
        compose.onNodeWithText("Вернуться к вводу").performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(0, submissions)
        }
    }

    private fun show(
        local: Boolean = true,
        cells: Map<Int, String> = addresses,
        modifier: Modifier = Modifier,
        bottom: Float = 0f,
    ) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                CompositionLocalProvider(LocalBottomPadding provides bottom) {
                    RecoveryConfirmation(
                        local = local,
                        addresses = cells,
                        state = phase,
                        onBack = { backs++ },
                        onConfirm = {
                            submissions++
                            phase = WalletCreationState.Saving
                        },
                        modifier = modifier,
                    )
                }
            }
        }
    }

    private fun capture(name: String, sheet: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val bitmap = if (sheet) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        } else {
            compose.onRoot().captureToImage().asAndroidBitmap()
        }
        File(compose.activity.cacheDir, "prism-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
