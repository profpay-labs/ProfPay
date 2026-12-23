package com.profpay.feature.contract.presentation.overview

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.contract.model.AgreementStatus
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealBlockchainData
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.domain.contract.model.DisputeStatus
import com.profpay.domain.contract.model.PaymentStatus
import com.profpay.domain.contract.model.UserTier
import com.profpay.feature.contract.presentation.ContractTestBottomBar
import com.profpay.feature.contract.presentation.ContractTestBottomBarLabel
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.feature.contract.presentation.deal.toCardState
import java.io.File
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SmartOverviewTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val tier = UserTier("Standard", "standard", 1)
    private val buyer = DealParticipant(1, 1000001, "buyer", "TBuyr0000000000000000000000005gH4p", tier)
    private val seller = DealParticipant(2, 1000002, "alex_work", "TSell000000000000000000000000R3kP7", tier)
    private val data = DealBlockchainData(
        seller.walletAddress, buyer.walletAddress, 125_500_000, 0, false, 2_500_000,
        PaymentStatus(true, true), AgreementStatus(false, false, false),
    )
    private val deal = Deal(
        19, 3, 5, "TQ6d7000000000000000000000000m6Y9e", data.amount, buyer, seller, emptyList(), data, null,
    )
    private val active = ContractOverview(
        address = deal.contractAddress, balance = BigDecimal("352.75"), openDeals = "2", closedDeals = "14",
    )
    private var dark by mutableStateOf(false)
    private var overview by mutableStateOf<ContractOverview?>(ContractOverview(walletName = "Кошелёк 1"))
    private var cards by mutableStateOf(emptyList<Deal>())
    private var event = ""

    @Test
    fun emptyOverviewMatchesInBothThemesAndOpensHelpAndBot() {
        show()
        checkThemes("empty", "Кошелёк 1", "Создать контракт", "Мои сделки", "Сделок пока нет", "Открыть Telegram-бота")

        compose.onNodeWithContentDescription("Как это работает?").performClick()
        compose.onNodeWithText("Понятно").performScrollTo().performClick()

        compose.onNodeWithText("Создать контракт").performScrollTo().performClick()
        assertEquals("create", event)
        compose.onNodeWithText("Открыть Telegram-бота").performScrollTo().performClick()
        assertEquals("bot", event)
    }

    @Test
    fun loadingDoesNotOfferCreationAndAnExistingContractWorksWithoutDeals() {
        overview = null
        show()
        compose.onNodeWithText("Создать контракт").assertDoesNotExist()
        compose.onNodeWithText("Сделок пока нет").assertDoesNotExist()

        compose.runOnIdle { overview = active.copy(balance = null, openDeals = null, closedDeals = null) }
        compose.onNodeWithText("— USDT").assertIsDisplayed()
        compose.onNodeWithText("Создать контракт").assertDoesNotExist()

        compose.runOnIdle { overview = active }
        checkThemes("contract", "352,75 USDT", "Перевыпустить контракт", "Мои сделки", "Сделок пока нет")

        compose.onNodeWithContentDescription("Меню адреса контракта").performClick()
        compose.onNodeWithText("Скопировать").performClick()
        assertEquals("copy:${deal.contractAddress}", event)

        compose.onNodeWithContentDescription("Меню адреса контракта").performClick()
        compose.onNodeWithText("Открыть в Tronscan").performClick()
        assertEquals("explorer:${deal.contractAddress}", event)
        compose.onNodeWithText("Перевыпустить контракт").performScrollTo().performClick()
        assertEquals("reissue", event)
    }

    @Test
    fun dealsKeepTheirActionsAndDetailsOnScrollAndReordering() {
        overview = active
        val second = deal.copy(dealId = 24, blockchainData = data.copy(paymentStatus = PaymentStatus(false, false)))
        cards = listOf(deal, second)
        show()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        checkThemes("deals", "352,75 USDT", "Открытых", "Закрытых", "Мои сделки", "Сделка №1")
        compose.onNodeWithText("Сделок пока нет").assertDoesNotExist()

        compose.onAllNodesWithText("Детали")[0].performScrollTo().performClick()
        compose.onNodeWithText("Общая комиссия").assertIsDisplayed()
        compose.onNodeWithText("@alex_work").performScrollTo().performClick()
        assertEquals("copy:${seller.username}", event)
        compose.onNodeWithContentDescription("Закрыть детали").performClick()

        compose.onAllNodesWithContentDescription("Контракт в Tronscan")[0].performScrollTo().performClick()
        assertEquals("explorer:${deal.contractAddress}", event)
        clickInList("Открыть спор")
        assertEquals("REJECT:19", event)
        clickInList("Отправить")
        assertEquals("ACCEPT:19", event)
        clickInList("Пополнить")
        assertEquals("ACCEPT:24", event)

        compose.runOnIdle { cards = listOf(second, deal) }
        clickInList("Пополнить")
        assertEquals("ACCEPT:24", event)
    }

    @Test
    fun pendingDealCanBeOpenedBeforeContractAndListCanReturnToTop() {
        val pending = deal.copy(blockchainDealId = 0, blockchainData = null)
        val waiting = pending.copy(buyer = seller, seller = buyer)
        cards = List(7) { waiting.copy(dealId = it.toLong() + 1) } + pending.copy(dealId = 8)
        show()

        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToIndex(0)

        compose.onNodeWithText("Создать контракт").assertIsDisplayed()
        compose.onNodeWithText("Сделок пока нет").assertDoesNotExist()

        list.performScrollToNode(hasText("Сделка №8"))
        compose.onNodeWithText("Сделка №8").performScrollTo().assertIsDisplayed()
        list.performTouchInput { swipeUp(startY = height * 0.65f) }
        val create = compose.onNodeWithText("Создать").assertIsDisplayed()
        val tab = compose.onNodeWithContentDescription(ContractTestBottomBarLabel)
        assertTrue(create.fetchSemanticsNode().boundsInRoot.bottom < tab.fetchSemanticsNode().boundsInRoot.top)
        create.performTouchInput { click() }
        assertEquals("ACCEPT:8", event)

        list.performScrollToIndex(0)
        compose.onNodeWithText("Создать контракт").assertIsDisplayed()
    }

    @Test
    fun disputeAmountsAndMissingDataCanBeViewedWithoutSubmittingAnything() {
        val dispute = DisputeStatus(
            "expert-address", 100_000_000, 25_500_000, emptyList(), false, false, 0, emptyList(), false, false, 0,
        )
        overview = active
        cards = listOf(
            deal.copy(
                disputeStatus = dispute,
                blockchainData = data.copy(agreementStatus = AgreementStatus(false, false, true)),
                seller = seller.copy(username = "long_seller_name_for_layout_tests"),
            ),
        )
        show()
        clickInList("Детали")
        compose.onNodeWithText("25,5 USDT").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("100 USDT").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(buyer.telegramId.toString()).performScrollTo().performClick()
        assertEquals("copy:${buyer.telegramId}", event)
        compose.onNodeWithContentDescription("Закрыть детали").performClick()

        compose.runOnIdle { cards = listOf(deal.copy(blockchainData = null)) }
        compose.onNodeWithText("Данные сделки пока недоступны").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Подтвердить").assertDoesNotExist()
        clickInList("Детали")
        compose.onNodeWithText("—").performScrollTo().assertIsDisplayed()
    }

    private fun clickInList(text: String) {
        val list = compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text))
        val button = compose.onNodeWithText(text).performScrollTo()
        val navigation = compose.onNodeWithContentDescription(ContractTestBottomBarLabel)

        // LazyColumn считает элемент видимым и под плавающей навигацией.
        val tab = navigation.fetchSemanticsNode().boundsInRoot
        val covered = button.fetchSemanticsNode().boundsInRoot.bottom - tab.top
        if (covered >= 0f) {
            list.performSemanticsAction(SemanticsActions.ScrollBy) { scroll ->
                scroll(0f, covered + tab.height / 2)
            }
        }

        assertTrue(button.fetchSemanticsNode().boundsInRoot.bottom < tab.top)
        button.assertIsDisplayed().performClick()
    }

    private fun show() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(bottomBar = { ContractTestBottomBar() }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        ContractOverviewScreen(
                            overview = overview,
                            cards = cards.map { it.toCardState(buyer.userId) },
                            onCreate = { event = "create" },
                            onReissue = { event = "reissue" },
                            onOpenBot = { event = "bot" },
                            onCopy = { event = "copy:$it" },
                            onExplorer = { event = "explorer:$it" },
                            onDealAction = { action, deal -> event = "$action:${deal.dealId}" },
                        )
                    }
                }
            }
        }
    }

    private fun checkThemes(name: String, vararg labels: String) {
        fun bounds() = labels.map { compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot }
        val light = bounds()
        capture("$name-light")

        compose.runOnIdle { dark = true }
        assertEquals(light, bounds())
        capture("$name-dark")
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "smart-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
