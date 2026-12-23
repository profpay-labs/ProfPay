package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.data.user.local.UserAgreementPreferences
import com.profpay.data.user.local.UserAgreementPreferences.Companion.ACCEPTED_RULES
import com.profpay.feature.onboarding.presentation.welcome.WelcomeRoute
import com.profpay.feature.onboarding.presentation.welcome.WelcomeScreen
import com.profpay.feature.onboarding.presentation.welcome.WelcomingViewModel
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import com.profpay.feature.onboarding.R as OnboardingR

class WelcomingScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val consent get() = compose.onNodeWithText("Я принимаю условия соглашения")
    private val proceed get() = compose.onNodeWithText("Продолжить")

    @Test
    fun lightWelcome() = checkConsent(dark = false)

    @Test
    fun darkWelcome() = checkConsent(dark = true)

    private fun checkConsent(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val file = "welcome-test-$theme"
        val context = compose.activity.applicationContext
        val preferences = context.getSharedPreferences(file, Context.MODE_PRIVATE)
        val viewModel = WelcomingViewModel(UserAgreementPreferences(preferences, Dispatchers.IO))
        val transitions = AtomicInteger()

        try {
            compose.setContent {
                WalletNavigationBottomBarTheme(compose.activity, dark) {
                    WelcomeRoute(viewModel) {
                        assertTrue(preferences.getBoolean(ACCEPTED_RULES, false))
                        transitions.incrementAndGet()
                    }
                }
            }

            consent.assertIsOff()
            proceed.assertIsNotEnabled()
            capture("welcome-$theme")

            openAgreement()
            compose.onNodeWithText("Общие положения").assertIsDisplayed()
            capture("sections-$theme")

            compose.onNodeWithText("Общие положения").performClick()
            compose.onNodeWithText("1.1.", substring = true).assertExists()
            capture("open-$theme")

            compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
            compose.onNodeWithText("Пользовательское соглашение").assertExists()
            consent.assertIsOff()
            assertFalse(preferences.contains(ACCEPTED_RULES))

            consent.performClick()
            proceed.assertIsEnabled()
            capture("accepted-$theme")
            openAgreement()
            consent.assertIsOn()
            compose.onNodeWithText("1.1.", substring = true).assertExists()
            consent.performClick()
            proceed.assertIsNotEnabled()
            compose.onNodeWithContentDescription("Назад к приветствию").performClick()
            consent.assertIsOff()
            assertFalse(preferences.contains(ACCEPTED_RULES))
            assertEquals(0, transitions.get())

            if (dark) openAgreement()

            consent.performClick()
            proceed.performClick()
            compose.waitUntil(5_000) { transitions.get() == 1 }
            proceed.assertIsNotEnabled()
        } finally {
            context.deleteSharedPreferences(file)
        }
    }

    @Test
    fun agreementSlidesInWithoutMovingTheControls() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                WelcomeScreen(saving = false) { error("Открытие документа не должно сохранять согласие") }
            }
        }

        val link = compose.onNodeWithText("Пользовательское соглашение")
        link.performScrollTo()
        val checkboxBounds = consent.fetchSemanticsNode().boundsInRoot
        val buttonBounds = proceed.fetchSemanticsNode().boundsInRoot

        compose.mainClock.autoAdvance = false
        try {
            link.performClick()
            compose.mainClock.advanceTimeBy(150)

            link.assertExists()
            val document = compose.onNodeWithText("Соглашение")
            val intermediate = document.fetchSemanticsNode().positionInRoot.x
            assertEquals(checkboxBounds, consent.fetchSemanticsNode().boundsInRoot)
            assertEquals(buttonBounds, proceed.fetchSemanticsNode().boundsInRoot)

            compose.mainClock.advanceTimeBy(400)
            link.assertDoesNotExist()
            assertTrue(intermediate > document.fetchSemanticsNode().positionInRoot.x)
            consent.assertIsOff()
            proceed.assertIsNotEnabled()
        } finally {
            compose.mainClock.autoAdvance = true
        }
    }

    @Test
    fun allSectionsCanBeOpenedAndCollapsed() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                WelcomeScreen(saving = false) { error("Просмотр не должен принимать соглашение") }
            }
        }

        openAgreement()
        val agreementSections = listOf(
            OnboardingR.array.agreement_general,
            OnboardingR.array.agreement_restrictions,
            OnboardingR.array.agreement_responsibility,
            OnboardingR.array.agreement_disclaimer,
            OnboardingR.array.agreement_privacy,
            OnboardingR.array.agreement_termination,
            OnboardingR.array.agreement_disputes,
            OnboardingR.array.agreement_final,
        )
        val list = compose.onNode(hasScrollToIndexAction())
        agreementSections.forEachIndexed { index, id ->
            val text = compose.activity.resources.getStringArray(id)
            list.performScrollToIndex(index)
            val title = compose.onNodeWithText(text.first())
            title.assertIsDisplayed().performClick()
            text.drop(1).forEach { compose.onNodeWithText(it).assertExists() }
            if (index == 7) capture("last-section")

            title.assertIsDisplayed().performClick()
            compose.onNodeWithText(text.last()).assertDoesNotExist()
            proceed.assertIsNotEnabled()
        }
    }

    @Test
    fun restoresTheReadingPositionAndTheUnsubmittedChoice() {
        val restore = StateRestorationTester(compose)
        restore.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                WelcomeScreen(saving = false) { error("Восстановление не должно подтверждать согласие") }
            }
        }

        consent.performClick()
        openAgreement()
        compose.onNodeWithText("Ограничения на использование").performClick()
        val paragraph = compose.onNodeWithText("2.3.", substring = true)
        paragraph.performScrollTo().assertIsDisplayed()
        val position = paragraph.fetchSemanticsNode().boundsInRoot

        restore.emulateSavedInstanceStateRestore()

        consent.assertIsOn()
        assertEquals(position, paragraph.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        proceed.assertIsEnabled()
    }

    private fun openAgreement() {
        compose.onNodeWithText("Пользовательское соглашение").performScrollTo().performClick()
        compose.onNodeWithText("Соглашение").assertIsDisplayed()
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
