package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.feature.wallet.presentation.archive.ArchivedCellsRoute
import com.profpay.feature.wallet.presentation.archive.ArchivedCellsViewModel
import com.profpay.feature.wallet.presentation.navigation.WalletAddress
import com.profpay.feature.wallet.presentation.navigation.WalletArchivedCells
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class WalletArchiveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)
    private val cells = MutableStateFlow<List<AddressWithTokensLocal>>(emptyList())
    private val trxAddress = "TDMcW3UC977JVo1UzgCQWEADiFjkiFJU97"
    private val usdtAddress = "TFeKTgUkV4ivBhWhzpGaH4dvaThongKRTn"

    @Test
    fun bothThemesKeepTabLayoutAndFundedTrxCellOpensTheExactRoute() {
        cells.value = archivedCells()
        showArchive(TokenType.TRX)
        waitForCell(trxAddress)

        compose.onNodeWithText("Все").assertIsSelected()
        cell(trxAddress).assertIsDisplayed()
        cell(usdtAddress).assertIsDisplayed()
        val allLayout = visibleBounds(trxAddress, usdtAddress)

        selectTab("С балансом")
        cell(trxAddress).assertIsDisplayed()
        cell(usdtAddress).assertIsNotDisplayed()
        val fundedLayout = visibleBounds(trxAddress)

        compose.runOnIdle { dark = true }
        assertEquals(fundedLayout, visibleBounds(trxAddress))
        cell(usdtAddress).assertIsNotDisplayed()

        selectTab("Все")
        assertEquals(allLayout, visibleBounds(trxAddress, usdtAddress))

        selectTab("С балансом")
        cell(trxAddress).performClick()
        compose.onNodeWithText(trxAddress).assertIsDisplayed()
        compose.onNodeWithText("TRX").assertIsDisplayed()
    }

    @Test
    fun emptyTabsGiveDistinctFeedbackAndUsdtCellCanOpenAfterLoading() {
        showArchive(TokenType.USDT)

        compose.onNodeWithText("У вас пока нет архивных сот...").assertIsDisplayed()
        selectTab("С балансом")
        compose.onNodeWithText("Нет архивных сот\nсо средствами").assertIsDisplayed()

        compose.runOnIdle { cells.value = archivedCells() }
        waitForCell(usdtAddress)
        cell(trxAddress).assertIsNotDisplayed()
        cell(usdtAddress).assertIsDisplayed()

        cell(usdtAddress).performClick()
        compose.onNodeWithText(usdtAddress).assertIsDisplayed()
        compose.onNodeWithText("USDT").assertIsDisplayed()
    }

    private fun showArchive(token: TokenType) {
        val addresses = Mockito.mock(AddressLocalRepository::class.java)
        val activeWallet = Mockito.mock(ActiveWalletManager::class.java)
        Mockito.`when`(activeWallet.activeWalletIdFlow).thenReturn(MutableStateFlow(1L))
        Mockito.`when`(addresses.observeArchivalAddressesWithTokens(1L, token.blockchainName)).thenReturn(cells)
        val viewModel = ArchivedCellsViewModel(addresses, activeWallet, Dispatchers.IO)

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val controller = rememberNavController()

                NavHost(controller, startDestination = WalletArchivedCells(token.tokenName)) {
                    composable<WalletArchivedCells> { entry ->
                        val route = entry.toRoute<WalletArchivedCells>()
                        ArchivedCellsRoute(
                            tokenName = route.tokenName,
                            onBack = { controller.navigateUp() },
                            onOpenAddress = { address, asset -> controller.navigate(WalletAddress(address, asset)) },
                            viewModel = viewModel,
                        )
                    }

                    composable<WalletAddress> { entry ->
                        val route = entry.toRoute<WalletAddress>()
                        Column {
                            Text(route.address)
                            Text(route.tokenName)
                        }
                    }
                }
            }
        }
    }

    private fun cell(address: String) = compose.onNodeWithText(address.take(7), substring = true)

    private fun selectTab(label: String) = compose.onNodeWithText(label).performClick().assertIsSelected()

    private fun visibleBounds(vararg addresses: String): List<Rect> {
        val tabs = listOf(compose.onNodeWithText("Все"), compose.onNodeWithText("С балансом"))
        val cards = addresses.map(::cell)

        return (tabs + cards).map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
    }

    private fun waitForCell(address: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(address.take(7), substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun archivedCells(): List<AddressWithTokensLocal> {
        val balance = 12_000_000L.toBigInteger()

        return listOf(
            archiveCell(id = 10L, address = trxAddress, funded = TokenType.TRX, balance = balance),
            archiveCell(id = 11L, address = usdtAddress, funded = TokenType.USDT, balance = balance),
        )
    }

    private fun archiveCell(id: Long, address: String, funded: TokenType, balance: BigInteger): AddressWithTokensLocal {
        val cell = WalletAddressLocal(
            id = id,
            walletId = 1L,
            blockchainName = funded.blockchainName,
            address = address,
            publicKey = "",
            isGeneralAddress = false,
            sotIndex = -1,
            sotDerivationIndex = id.toInt(),
        )

        val tokens = TokenType.entries.mapIndexed { index, token ->
            val frozen = if (token == funded) BigInteger.ZERO else balance
            TokenBalanceLocal(index + 1L, token.tokenName, balance, frozen)
        }

        return AddressWithTokensLocal(cell, tokens)
    }
}
