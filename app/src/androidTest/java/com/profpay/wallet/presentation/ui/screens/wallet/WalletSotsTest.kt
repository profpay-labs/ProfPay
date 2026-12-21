package com.profpay.wallet.presentation.ui.screens.wallet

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
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.feature.wallet.walletArchivalSots.ArchivalAddressListFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.WalletSotsBalance
import com.profpay.wallet.presentation.ui.navigation.BottomBarTab
import com.profpay.wallet.presentation.ui.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import java.io.File
import java.math.BigInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WalletSotsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private var token by mutableStateOf(TokenName.USDT)
    private var event = ""
    private val entries = listOf(125500000, 0, 48000000, 3800000, 0, 62000000, 7500000).mapIndexed { index, amount ->
        val address = WalletAddressLocal(
            id = index + 10L, walletId = 1, blockchainName = "Tron", address = "TCell0${index}DemoWalletAddressNumber0000${index}",
            publicKey = "", isGeneralAddress = index == 0, sotIndex = index.toByte(), sotDerivationIndex = index,
        )
        AddressWithTokensLocal(
            address,
            listOf(
                TokenBalanceLocal(1, "USDT", (amount + 1).toBigInteger(), BigInteger.ONE),
                TokenBalanceLocal(2, "TRX", (index + 1).toBigInteger(), BigInteger.ZERO),
            ),
        )
    }
    private var addresses by mutableStateOf<List<AddressWithTokensLocal>?>(entries.reversed())

    @Test
    fun selectingEveryCellLiftsItsFaceAndKeepsTheSameLayoutInBothThemes() {
        show()
        compose.onNodeWithText("246,80 USDT").assertIsDisplayed()

        val initial = (1..7).map { cell(it).fetchSemanticsNode().boundsInRoot }
        for (number in listOf(5, 6, 2, 7, 3, 4, 1, 5)) {
            cell(number).performTouchInput { click() }
            cell(number).assertIsSelected()
            compose.onNodeWithText(if (number == 1) "Главная сота" else "Сота $number").assertIsDisplayed()
            if (number != 1) {
                val face = cell(number).fetchSemanticsNode().boundsInRoot
                assertTrue(face.center.y < initial[number - 1].center.y)
                assertEquals(initial[number - 1].center.x, face.center.x, 1f)
            }
        }
        assertEquals("", event)
        val light = (1..7).map { cell(it).fetchSemanticsNode().boundsInRoot }
        capture("light")
        compose.runOnIdle { dark = true }
        assertEquals(light, (1..7).map { cell(it).fetchSemanticsNode().boundsInRoot })
        capture("dark")

        cell(5).performClick()
        assertEquals("receive:14", event)
    }

    @Test
    fun mainAddressRequiresConfirmationAndCannotBeReplaced() {
        show()
        cell(1).performClick()
        compose.onNodeWithText("Вернуться к сотам").performClick()
        assertEquals("", event)

        compose.onNodeWithText("Главная сота").performTouchInput { longClick() }
        compose.onNodeWithText("Заменить адрес").assertDoesNotExist()
        compose.onNodeWithText("Получить USDT").performClick()
        compose.onNodeWithText("Всё равно открыть").performClick()
        assertEquals("receive:10", event)
    }

    @Test
    fun changingAssetKeepsTheChosenSlotAndAddressActions() {
        show()
        cell(5).performClick()
        compose.onNodeWithText("USDT").performClick()
        compose.onNodeWithText("TRX").performClick()
        compose.onNodeWithText("0,000028 TRX").assertIsDisplayed()
        cell(5).assertIsSelected()
        compose.onNodeWithText("0,000005 TRX").assertIsDisplayed()
        compose.onNodeWithText("Сота 5").performClick()
        assertEquals("address:14", event)

        compose.onNodeWithText("Сота 5").performTouchInput { longClick() }
        compose.onNodeWithText("Заменить адрес").performClick()
        compose.onNodeWithText("Заменить").performClick()
        assertEquals("replace:14", event)

        compose.onNodeWithText("Все 7").performClick()
        compose.onNodeWithText("Все адреса").assertIsDisplayed()
        capture("addresses")
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Сота 7"))
        compose.onNodeWithText("Сота 7").performTouchInput { longClick() }
        compose.onNodeWithText("Получить AML").performClick()
        compose.onNodeWithText("К операциям").performClick()
        assertEquals("address:16", event)

        list.performScrollToNode(hasText("Архивные соты"))
        compose.onNodeWithText("Архивные соты").performScrollTo().performClick()
        assertEquals("archive", event)
        compose.onNodeWithContentDescription("Вернуться к сотам").performClick()
        cell(5).assertIsSelected()
    }

    @Test
    fun lastArchivedAddressScrollsAboveThePanel() {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(Modifier.size(320.dp, 360.dp), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        ArchivalAddressListFeature(entries, tokenName = TokenName.USDT.tokenName) { event = "address" }
                    }
                }
            }
        }

        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark = isDark }
            val list = compose.onNode(hasScrollToIndexAction())
            val tab = compose.onNodeWithContentDescription("Кошелёк").fetchSemanticsNode().boundsInRoot
            assertTrue(list.fetchSemanticsNode().boundsInRoot.bottom >= tab.bottom)

            list.performScrollToIndex(entries.lastIndex)
            val last = compose.onNodeWithText("TCell06", substring = true).assertIsDisplayed()
            assertTrue(last.fetchSemanticsNode().boundsInRoot.bottom < tab.top)
        }
    }

    @Test
    fun loadingAndMissingAddressesCannotRedirectToAnotherSlot() {
        addresses = null
        show()
        cell(5).assertIsNotEnabled()
        val archived = entries[1].let { it.copy(address = it.address.copy(sotIndex = -1)) }
        compose.runOnIdle { addresses = listOf(entries[4], archived, entries[0]) }
        cell(2).assertIsNotEnabled()
        compose.onNodeWithText("125,50 USDT").assertIsDisplayed()

        cell(5).performClick()
        compose.runOnIdle { addresses = listOf(entries[0]) }
        cell(5).assertIsNotEnabled()
        compose.runOnIdle { addresses = listOf(entries[0], entries[4].copy(address = entries[4].address.copy(id = 44))) }
        cell(5).performClick()
        assertEquals("receive:44", event)
    }

    @Test
    fun compactWalletLiftsTheSelectionAndAlignsTheFullAmountToTheRight() {
        val entry = entries[4]
        val large = entry.tokens.first().copy(balance = 123456789011L.toBigInteger())
        addresses = entries.toMutableList().apply { set(4, entry.copy(tokens = listOf(large))) }
        show(Modifier.size(320.dp, 600.dp))

        val fifth = cell(5)
        val start = fifth.fetchSemanticsNode().boundsInRoot.center.y
        compose.mainClock.autoAdvance = false
        fifth.performClick()
        compose.mainClock.advanceTimeBy(80)
        val moving = fifth.fetchSemanticsNode().boundsInRoot.center.y
        compose.mainClock.advanceTimeBy(350)
        compose.mainClock.autoAdvance = true
        val end = fifth.fetchSemanticsNode().boundsInRoot.center.y
        assertTrue("Сота должна плавно подняться", start > moving && moving > end)

        fifth.assertIsSelected()
        capture("compact")
        val amount = compose.onNodeWithText("123\u00A0456,78901 $", useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode()
        val row = compose.onNodeWithText("Сота 5").assertIsDisplayed().fetchSemanticsNode()
        val inset = (row.boundsInRoot.right - amount.boundsInRoot.right) / compose.density.density
        assertEquals(14f, inset, 1f)
        compose.onNodeWithContentDescription("Меню соты 5").assertDoesNotExist()
    }

    private fun cell(number: Int) = compose.onNode(
        hasContentDescription(if (number == 1) "Главная сота," else "Сота $number,", substring = true),
    )

    private fun show(modifier: Modifier = Modifier) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                Scaffold(modifier.testTag("wallet"), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(LocalBottomPadding provides padding.calculateBottomPadding().value) {
                        WalletSotsContent(
                            balance = addresses?.let { WalletSotsBalance(it, token) },
                            token = token,
                            onTokenChange = { token = it },
                            onBack = { event = "back" },
                            onAddress = { event = "address:${it.id}" },
                            onReceive = { event = "receive:${it.id}" },
                            onReplace = { event = "replace:${it.id}" },
                            onArchive = { event = "archive" },
                        )
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        val image = compose.onNodeWithTag("wallet").captureToImage().asAndroidBitmap()
        File(compose.activity.cacheDir, "prism-$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
