package com.profpay.wallet.presentation.ui.screens.wallet

import android.content.ClipDescription
import android.content.ClipboardManager
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.WalletProfileSummary
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.onboarding.presentation.recovery.RecoveryConfirmationScreen
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.management.WalletManagementScreen
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.BottomButtonsForCoRFeature
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.TitleCreateOrRecoveryWalletFeature
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class WalletSystemTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var wallets by mutableStateOf(
        listOf(
            WalletProfileSummary(1, "Wallet 1", "TDMcW3UC977JVo1UzgCQWEADiFjkiFJU97"),
            WalletProfileSummary(2, "Wallet 2", "TFeKTgUkV4ivBhWhzpGaH4dvaThongKRTn"),
        ),
    )
    private var dark by mutableStateOf(false)
    private var connection by mutableStateOf(ConnectionState())
    private var selection by mutableStateOf(ActiveWalletManager.Selection(1L))
    private val lock = AppLockManager(Mockito.mock(PinManager::class.java)).apply { unlock() }
    private val events = mutableListOf<String>()

    @Test
    fun bothThemesHaveIdenticalLayoutAndCardsSwitchWallets() {
        show()
        val cards = listOf("Кошельки", "Wallet 1", "Wallet 2", "Добавить кошелёк")
        fun bounds() = cards.map { compose.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot }

        val initial = bounds()
        compose.onNodeWithText("Wallet 1").assertIsSelected()
        compose.onNodeWithText("Wallet 2").assertIsNotSelected()
        compose.onNodeWithText("TDMcW3…iFJU97").assertIsDisplayed()
        capture("light")

        compose.runOnIdle { dark = true }
        assertEquals(initial, bounds())
        capture("dark")

        compose.onNodeWithText("Wallet 2").performClick()
        compose.onNodeWithText("Wallet 2").assertIsSelected()
        compose.onNodeWithText("Wallet 1").assertIsNotSelected()
        compose.onNodeWithContentDescription("Назад").performClick()
        compose.runOnIdle { assertEquals(listOf("select:2", "opened", "back"), events) }
    }

    @Test
    fun menuIsSeparateFromCardTapAndCanOpenTheSelectedProfile() {
        show()
        compose.onNodeWithContentDescription("Действия с Wallet 2").performClick()
        compose.onNodeWithText("Управлять").assertIsDisplayed()
        capture("menu", sheet = true)
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        compose.onNodeWithText("Перейти").performClick()
        compose.onNodeWithText("Wallet 2").assertIsSelected()
        compose.runOnIdle { assertEquals(listOf("select:2", "opened"), events) }
    }

    @Test
    fun renameFiltersCharactersAndOnlyChangesTheRequestedWallet() {
        dark = true
        show()
        manage("Wallet 2")
        capture("manage", sheet = true)

        compose.onNodeWithText("Переименовать").performClick()
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Очистить название").performClick()
        compose.onNodeWithText("Сохранить").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextReplacement("  Ре<з>ерв  ")
        capture("rename", sheet = true)
        compose.onNodeWithText("Сохранить").performClick()

        compose.onNodeWithText("Резерв").assertIsNotSelected()
        compose.onNodeWithText("Wallet 1").assertIsSelected()
        compose.runOnIdle { assertEquals(listOf("rename:2"), events) }
    }

    @Test
    fun deletionRequiresConfirmationAndCanBeCancelled() {
        show()
        manage("Wallet 2")
        capture("manage-light", sheet = true)
        compose.onNodeWithText("Удалить кошелёк").performClick()
        compose.onNodeWithText(requireNotNull(wallets[1].generalAddress)).assertIsDisplayed()
        compose.onNodeWithText("История операций сохранится", substring = true).assertIsDisplayed()
        capture("delete", sheet = true)
        compose.onNodeWithText("Назад").performClick()
        compose.runOnIdle { assertTrue(events.isEmpty()) }

        compose.onNodeWithText("Удалить кошелёк").performClick()
        compose.onNodeWithText("Подтвердить удаление").performClick()
        compose.onNodeWithText("Wallet 2").assertDoesNotExist()
        compose.onNodeWithText("Wallet 1").assertIsSelected()
        compose.runOnIdle { assertEquals(listOf("delete:2"), events) }
    }

    @Test
    fun matchingNamesAreDisambiguatedByAddressBeforeDeletion() {
        wallets = wallets.map { it.copy(name = "Личный") }
        show()

        compose.onAllNodesWithContentDescription("Действия с Личный")[1].performClick()
        compose.onNodeWithText("Управлять").performClick()
        compose.onNodeWithText("Удалить кошелёк").performClick()

        compose.onNodeWithText(requireNotNull(wallets[1].generalAddress)).assertIsDisplayed()
        compose.onNodeWithText(requireNotNull(wallets[0].generalAddress)).assertDoesNotExist()
        compose.onNodeWithText("Подтвердить удаление").performClick()
        compose.runOnIdle { assertEquals(listOf("delete:2"), events) }
    }

    @Test
    fun capsuleLeavesWalletManagementAvailableInBothThemes() {
        connection = ConnectionState(internet = false)
        show()
        compose.onNodeWithText("Офлайн").assertIsDisplayed()
        capture("offline-light")
        compose.runOnIdle { dark = true }
        capture("offline-dark")
        compose.onNodeWithText("Офлайн").performClick()
        compose.onNodeWithText("Нет интернета").assertIsDisplayed()
        capture("offline-expanded", sheet = true)
        compose.onNodeWithText("Проверить связь").performClick()

        manage("Wallet 1")
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("reveal:1"), events) }
    }

    @Test
    fun secretIsRequestedOnDemandAndDiscardedWhenHidden() {
        show()
        manage("Wallet 1")
        compose.runOnIdle { assertTrue(events.isEmpty()) }
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed().performClick()
        compose.onNodeWithText("Скопировано").assertIsDisplayed()
        compose.runOnIdle {
            val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
            val extras = requireNotNull(clipboard.primaryClipDescription?.extras)
            assertTrue(extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE))
            clipboard.clearPrimaryClip()
        }
        compose.onNodeWithText("Скрыть сид-фразу").performScrollTo().performClick()

        compose.onNodeWithText("Скопировать").assertDoesNotExist()
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.runOnIdle { assertEquals(listOf("reveal:1"), events) }
    }

    @Test
    fun switchingWalletClosesTheSeedAndTheOldWalletCannotOpenIt() {
        show()
        manage("Wallet 1")
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed()

        compose.runOnIdle { selection = ActiveWalletManager.Selection(2L) }

        compose.onNodeWithText("Скопировать").assertDoesNotExist()
        compose.onNodeWithText("Посмотреть сид-фразу").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Закрыть").performClick()

        manage("Wallet 2")
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("reveal:1", "reveal:2"), events) }
    }

    @Test
    fun lockingClosesTheSeedAndUnlockingRequiresAnotherExplicitRequest() {
        show()
        manage("Wallet 1")
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed()

        compose.runOnIdle { lock.lock() }
        compose.onNodeWithText("Скопировать").assertDoesNotExist()
        compose.onNodeWithText("Посмотреть сид-фразу").assertIsNotEnabled()

        compose.runOnIdle { lock.unlock() }
        compose.onNodeWithText("Скопировать").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("reveal:1"), events) }
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("reveal:1", "reveal:1"), events) }
    }

    @Test
    fun leavingTheAppHidesTheWordsUntilTheNextExplicitRequest() {
        show()
        manage("Wallet 1")
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Скопировать").assertIsDisplayed()

        val activity = compose.activityRule.scenario
        activity.moveToState(Lifecycle.State.CREATED)
        activity.moveToState(Lifecycle.State.RESUMED)

        compose.onNodeWithText("Скопировать").assertDoesNotExist()
        compose.onNodeWithText("Посмотреть сид-фразу").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("reveal:1"), events) }
    }

    @Test
    fun failedRevealNeverOffersCopyAndReturnsToManagement() {
        show(loadSeed = { throw IllegalStateException() })
        manage("Wallet 1")
        compose.onNodeWithText("Посмотреть сид-фразу").performClick()
        compose.onNodeWithText("Не удалось открыть сид-фразу", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Скопировать").assertDoesNotExist()
        compose.onNodeWithText("Скрыть сид-фразу").performClick()
        compose.onNodeWithText("Переименовать").assertIsDisplayed()
    }

    @Test
    fun emptyListOffersBothOnboardingPaths() {
        wallets = emptyList()
        show()
        compose.onNodeWithText("Добавить кошелёк").performClick()
        compose.onNodeWithText("Создать новый кошелёк").performClick()
        compose.onNodeWithText("Добавить кошелёк").performClick()
        compose.onNodeWithText("Восстановить кошелёк").performClick()
        compose.runOnIdle { assertEquals(listOf("create", "recover"), events) }
    }

    @Test
    fun addSheetCanBeDismissedWithoutChangingSelection() {
        show()
        compose.onNodeWithText("Добавить кошелёк").performClick()
        compose.onNodeWithText("Создать новый кошелёк").assertIsDisplayed()
        capture("add", sheet = true)
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.onNodeWithText("Wallet 1").assertIsSelected()
        compose.runOnIdle { assertTrue(events.isEmpty()) }
    }

    @Test
    fun smallScreenScrollsPastLongNamesAndMissingAddresses() {
        val name = "Мой запасной кошелёк"
        wallets = listOf(wallets.first().copy(name = name)) + (2L..10L).map { WalletProfileSummary(it, "Wallet $it") }
        show(Modifier.size(320.dp, 600.dp))
        compose.onNodeWithText(name).assertIsDisplayed()
        compose.onNodeWithContentDescription("Действия с $name").assertIsDisplayed()
        capture("compact")

        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Добавить кошелёк"))
        compose.onNodeWithText("Добавить кошелёк").performScrollTo().assertIsDisplayed().performClick()
        compose.onNodeWithText("Восстановить кошелёк").assertIsDisplayed()
    }

    @Test
    fun recoveryControlsStayAboveNavigationOnCompactScreens() {
        var confirming by mutableStateOf(false)

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(
                    modifier = Modifier.size(320.dp, 440.dp).testTag("wallet"),
                    bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} },
                ) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        if (confirming) {
                            RecoveryConfirmationScreen(
                                local = true,
                                addresses = mapOf(0 to "TDMcW3UC977JVo1UzgCQWEADiFjkiFJU97"),
                                state = WalletCreationState.Ready,
                                onBack = {},
                                onConfirm = { events += "confirm" },
                            )
                        } else {
                            TitleCreateOrRecoveryWalletFeature(
                                title = "Восстановление",
                                bottomContent = {
                                    BottomButtonsForCoRFeature(
                                        goToBack = {},
                                        goToNext = { confirming = true },
                                        allowGoToNext = true,
                                        currentScreen = 1,
                                        quantityScreens = 1,
                                    )
                                },
                            ) {}
                        }
                    }
                }
            }
        }

        val tab = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot
        val next = compose.onNodeWithContentDescription("Далее").assertIsDisplayed()
        assertTrue(next.fetchSemanticsNode().boundsInRoot.bottom < tab.top)
        next.performTouchInput { click() }

        compose.onNodeWithTag("wallet").performTouchInput { swipeUp(startY = height * 0.6f) }
        val confirm = compose.onNodeWithContentDescription("Восстановить кошелёк").assertIsDisplayed()
        assertTrue(confirm.fetchSemanticsNode().boundsInRoot.bottom < tab.top)
        confirm.performTouchInput { swipeRight(startX = 20f, endX = width - 20f) }
        compose.runOnIdle { assertEquals(listOf("confirm"), events) }
    }

    private fun manage(name: String) {
        compose.onNodeWithContentDescription("Действия с $name").performClick()
        compose.onNodeWithText("Управлять").performClick()
        compose.onNodeWithText("Переименовать").assertIsDisplayed()
    }

    private data class SeedAccess(
        val selection: ActiveWalletManager.Selection,
        val session: AppLockManager.UnlockedSession,
    ) {
        val walletId get() = selection.walletId
    }

    private fun show(
        modifier: Modifier = Modifier,
        loadSeed: suspend (Long) -> String = {
            events += "reveal:$it"
            List(12) { "•" }.joinToString(" ")
        },
    ) {
        compose.setContent {
            val session by lock.unlockedSession.collectAsStateWithLifecycle()

            WalletNavigationBottomBarTheme(compose.activity, dark) {
                ConnectionHost(connection, {}) {
                    Scaffold(modifier.testTag("wallet"), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                        CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                            CustomScaffoldWallet { bottomPadding ->
                                WalletManagementScreen(
                                    wallets = wallets,
                                    currentId = selection.walletId,
                                    bottomPadding = bottomPadding.dp,
                                    onCreate = { events += "create" },
                                    onRecover = { events += "recover" },
                                    onSelect = { id ->
                                        selection = ActiveWalletManager.Selection(id)
                                        events += "select:$id"
                                        events += "opened"
                                    },
                                    onRename = { id, name ->
                                        events += "rename:$id"
                                        wallets = wallets.map { if (it.id == id) it.copy(name = name) else it }
                                    },
                                    onDelete = { id ->
                                        events += "delete:$id"
                                        wallets = wallets.filterNot { it.id == id }
                                    },
                                    seedAccessForWallet = { id ->
                                        session
                                            ?.takeIf { id == selection.walletId }
                                            ?.let { SeedAccess(selection, it) }
                                    },
                                    allowsSeed = { access ->
                                        access.selection === selection && access.session === lock.unlockedSession.value
                                    },
                                    loadSeed = { loadSeed(it.walletId) },
                                    header = {
                                        CustomTopAppBar(
                                            title = stringResource(R.string.wallet_management_title),
                                            goToBack = { events += "back" },
                                        )
                                    },
                                )
                            }
                        }
                    }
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
            compose.onNodeWithTag("wallet").captureToImage().asAndroidBitmap()
        }

        File(compose.activity.cacheDir, "cards-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
