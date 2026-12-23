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
import androidx.compose.ui.test.assertIsSelected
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
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.onboarding.presentation.recovery.RecoveryConfirmationScreen
import com.profpay.feature.onboarding.presentation.recovery.activeCellAddresses
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RecoveryConfirmationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var phase by mutableStateOf<WalletCreationState>(WalletCreationState.Ready)
    private var submissions = 0
    private var backs = 0
    private var fileRequests = 0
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
    fun closingMergeByButtonBackOrSwipeCancelsTheImport() {
        val offer = ProfileMergeOffer(UUID.randomUUID().toString(), 3, true, true)
        val request = WalletCreationState.MergeRequired(addresses.getValue(0), offer)
        phase = request
        show(local = false)

        val title = compose.onNodeWithText("Объединить профили?")
        val slider = compose.onNodeWithContentDescription("Отправить запрос на объединение")
        title.assertIsDisplayed()
        compose.onNodeWithText("все 3 кошелька", substring = true).assertExists()
        compose.onNodeWithText("Резервный файл другого профиля", substring = true).assertExists()
        compose.onNodeWithText("заново подтвердить вход", substring = true).assertExists()
        compose.onNodeWithText("создайте новый файл", substring = true).assertExists()
        val initialBounds = slider.fetchSemanticsNode().boundsInRoot
        capture("merge-light", sheet = true)

        compose.onNodeWithText("Отменить импорт").performScrollTo().performClick()
        title.assertDoesNotExist()

        compose.runOnIdle {
            dark = true
            phase = request
        }
        title.assertIsDisplayed()
        assertEquals(initialBounds, slider.fetchSemanticsNode().boundsInRoot)
        capture("merge-dark", sheet = true)
        pressBack()
        title.assertDoesNotExist()

        compose.runOnIdle { phase = request }
        title.assertIsDisplayed().performTouchInput {
            swipe(center, center + Offset(0f, 1600f), durationMillis = 300)
        }
        title.assertDoesNotExist()

        compose.runOnIdle { phase = request }
        compose.onNodeWithContentDescription("Закрыть и отменить импорт").performClick()
        title.assertDoesNotExist()

        compose.runOnIdle {
            assertEquals(4, backs)
            assertEquals(0, submissions)
        }
    }

    @Test
    fun mergeRequiresACompleteSwipeFromTheHandle() {
        val offer = ProfileMergeOffer(UUID.randomUUID().toString(), 3, true, true)
        phase = WalletCreationState.MergeRequired(addresses.getValue(0), offer)
        show(local = false)

        val slider = compose.onNodeWithContentDescription("Отправить запрос на объединение")
        slider.performScrollTo().assertIsDisplayed().performTouchInput {
            click()
            swipe(Offset(centerY, centerY), center)
            swipe(center, centerRight)
        }
        compose.runOnIdle {
            assertEquals(0, submissions)
            assertEquals(0, backs)
        }

        slider.performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }
        slider.assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, submissions)
            assertEquals(WalletCreationState.Saving, phase)
        }
    }

    @Test
    fun singleWalletHasAnAccessibleMergeActionWithoutAFileWarning() {
        val offer = ProfileMergeOffer(UUID.randomUUID().toString(), 1, false, false)
        phase = WalletCreationState.MergeRequired(addresses.getValue(0), offer)
        show(local = false)

        compose.onNodeWithText("Перейдут этот кошелёк", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Объединение необратимо.").assertIsDisplayed()
        compose.onNodeWithText("Резервный файл", substring = true).assertDoesNotExist()
        capture("merge-single", sheet = true)

        compose.onNodeWithContentDescription("Объединить профили").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle {
            assertEquals(1, submissions)
            assertEquals(WalletCreationState.Saving, phase)
        }
    }

    @Test
    fun mergeApprovalKeepsFileAndCheckActionsSeparateAndHidesBothAfterDenial() {
        fun approval(file: Boolean) = WalletCreationState.Failed(
            title = "Подтвердите объединение",
            message = "На доверенном телефоне другого профиля откройте «Настройки» → «Безопасность» → «Активные устройства».",
            retryable = true,
            profileAdmission = RestoreAdmission.Waiting,
            allowRecoveryFile = file,
            mergeApproval = true,
        )

        phase = approval(file = true)
        show(local = false)
        val openFile = compose.onNodeWithText("Открыть резервный файл")
        val check = compose.onNodeWithText("Проверить подтверждение")

        check.assertIsDisplayed()
        capture("merge-approval-light", sheet = true)
        compose.runOnIdle { dark = true }
        capture("merge-approval-dark", sheet = true)
        openFile.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, fileRequests)
            assertEquals(0, submissions)
            phase = approval(file = false)
        }

        openFile.assertDoesNotExist()
        check.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, submissions)
            phase = WalletCreationState.Failed(
                title = "Объединение отклонено",
                message = "Кошелёк не импортирован.",
                profileAdmission = RestoreAdmission.Denied,
                mergeApproval = true,
            )
        }

        openFile.assertDoesNotExist()
        check.assertDoesNotExist()
        compose.onNodeWithText("Вернуться к вводу").performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(1, submissions)
        }
    }

    @Test
    fun loginMethodsKeepTheirLayoutAndOnlyTheButtonStartsAnAction() {
        phase = loginRequest()
        show(local = false)

        val phone = compose.onNodeWithText("Телефон")
        val file = compose.onNodeWithText("Резервный файл")
        val check = compose.onNodeWithText("Проверить вход")
        val choose = compose.onNodeWithText("Выбрать файл")

        phone.assertIsSelected()
        compose.onNodeWithText("Активные устройства").assertIsDisplayed()
        val phoneBounds = phone.fetchSemanticsNode().boundsInRoot
        val actionBounds = check.fetchSemanticsNode().boundsInRoot
        capture("login-light", sheet = true)

        compose.runOnIdle { dark = true }
        assertEquals(phoneBounds, phone.fetchSemanticsNode().boundsInRoot)
        assertEquals(actionBounds, check.fetchSemanticsNode().boundsInRoot)
        capture("login-dark", sheet = true)

        file.performClick().assertIsSelected()
        compose.onNodeWithText("Файл действует один раз", substring = true).assertIsDisplayed()
        check.assertDoesNotExist()
        capture("login-file-dark", sheet = true)

        compose.runOnIdle {
            assertEquals(0, fileRequests)
            assertEquals(0, submissions)
            dark = false
        }
        file.assertIsSelected()
        capture("login-file-light", sheet = true)

        choose.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, fileRequests)
            assertEquals(0, submissions)
        }

        phone.performScrollTo().performClick()
        choose.assertDoesNotExist()
        check.performScrollTo().performClick()
        compose.onNodeWithText("Проверяем…").assertIsNotEnabled()
        file.assertIsNotEnabled()

        compose.runOnIdle {
            assertEquals(1, submissions)
            phase = loginRequest(message = "Вход ещё не подтверждён.")
        }
        compose.onNodeWithText("Вход ещё не подтверждён.").performScrollTo().assertIsDisplayed()
        phone.assertIsSelected()
        compose.onNodeWithText("Отменить восстановление").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(1, submissions)
        }
    }

    @Test
    fun failedFileKeepsBothLoginMethodsButDeniedRequestHasNoRetry() {
        phase = WalletCreationState.Failed(
            "Файл не подошёл", "Файл уже использован.",
            retryable = true,
            profileAdmission = RestoreAdmission.InvalidRecoveryFile,
        )
        show(local = false)
        compose.onNodeWithText("Файл не подошёл").assertIsDisplayed()
        compose.onNodeWithText("Резервный файл").assertIsSelected()
        compose.onNodeWithText("Выбрать файл").performScrollTo().performClick()

        compose.runOnIdle {
            assertEquals(1, fileRequests)
            phase = WalletCreationState.Failed(
                "Файл недоступен", "Не удалось открыть системный выбор файла.",
                retryable = true,
                profileAdmission = RestoreAdmission.Waiting,
                filePickerFailed = true,
            )
        }
        compose.onNodeWithText("Файл недоступен").assertIsDisplayed()
        compose.onNodeWithText("Телефон").performClick()
        compose.onNodeWithText("Проверить вход").performScrollTo().performClick()

        compose.runOnIdle {
            phase = WalletCreationState.Failed(
                "Вход отклонён", "Кошелёк не добавлен.",
                profileAdmission = RestoreAdmission.Denied,
            )
        }
        compose.onNodeWithText("Вход отклонён").assertIsDisplayed()
        compose.onNodeWithText("Проверить вход").assertDoesNotExist()
        compose.onNodeWithText("Резервный файл").assertDoesNotExist()
        compose.onNodeWithText("Выбрать файл").assertDoesNotExist()
        capture("login-denied", sheet = true)

        compose.onNodeWithText("Вернуться к вводу").performClick()
        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(1, submissions)
            assertEquals(1, fileRequests)
        }
    }

    @Test
    fun phoneOnlyLoginCanBeDismissedWithoutSubmitting() {
        phase = loginRequest(file = false)
        show(local = false)

        compose.onNodeWithText("Резервный файл").assertDoesNotExist()
        compose.onNodeWithText("Выбрать файл").assertDoesNotExist()
        compose.onNodeWithText("Проверить вход").assertIsDisplayed()
        pressBack()

        compose.runOnIdle {
            assertEquals(1, backs)
            assertEquals(0, submissions)
            assertEquals(0, fileRequests)
        }
    }

    private fun loginRequest(
        file: Boolean = true,
        message: String = "Разрешите вход в ProfPay и вернитесь на этот телефон.",
    ) = WalletCreationState.Failed(
        title = "Подтвердите вход",
        message = message,
        retryable = true,
        profileAdmission = RestoreAdmission.Waiting,
        allowRecoveryFile = file,
    )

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
                    RecoveryConfirmationScreen(
                        local = local,
                        addresses = cells,
                        state = phase,
                        onBack = {
                            backs++
                            if (phase is WalletCreationState.MergeRequired) phase = WalletCreationState.Cancelled
                        },
                        onMerge = { offer ->
                            assertTrue(offer === phase)
                            submissions++
                            phase = WalletCreationState.Saving
                        },
                        openRecoveryFile = { fileRequests++ },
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
