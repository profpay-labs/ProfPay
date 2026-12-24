package com.profpay.wallet.presentation.ui.screens.wallet

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.test.platform.app.InstrumentationRegistry
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.profpay.core.tron.impl.AddressUtilitiesImpl
import com.profpay.data.wallet.repository.WalletAddressQueriesImpl
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.feature.wallet.presentation.components.share.receiveShareIntent
import com.profpay.feature.wallet.presentation.navigation.WalletReceive
import com.profpay.feature.wallet.presentation.receive.ReceiveScreen
import com.profpay.feature.wallet.presentation.receive.ReceiveState
import com.profpay.feature.wallet.presentation.receive.ReceiveViewModel
import com.profpay.feature.wallet.presentation.receive.WalletReceiveRoute
import com.profpay.wallet.R
import com.profpay.wallet.presentation.navigation.BottomBarTab
import com.profpay.wallet.presentation.navigation.WalletBottomBar
import com.profpay.wallet.presentation.ui.components.custom.LocalBottomPadding
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class ReceiveTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val cell = WalletAddressLocal(
        id = 2, walletId = 1, blockchainName = "Tron", address = "TDMcW3UC977JVo1UzgCQWEADiFjkiFJU97",
        publicKey = "", isGeneralAddress = false, sotIndex = 1, sotDerivationIndex = 1,
    )
    private var state by mutableStateOf<ReceiveState>(ReceiveState.Ready(cell, "Wallet 1", "USDT"))
    private var dark by mutableStateOf(false)
    private var copied: String? = null
    private var shared: Intent? = null
    private var back = false

    @Test
    fun bothThemesKeepLayoutAndEncodeTheSelectedAddressUnderTheLogo() {
        show()
        waitForCode()

        val nodes = listOf(
            compose.onNodeWithText("Получить"),
            compose.onNodeWithText("Сота 2"),
            compose.onNodeWithText("Wallet 1"),
            compose.onNodeWithContentDescription("QR-код адреса"),
            compose.onNodeWithContentDescription(cell.address),
            compose.onNodeWithText("Скопировать адрес"),
            compose.onNodeWithContentDescription("Поделиться адресом"),
        )
        val light = nodes.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot }
        assertCode(compose.onNodeWithContentDescription("QR-код адреса"), cell.address)
        capture("light")

        compose.runOnIdle { dark = true }
        assertEquals(light, nodes.map { it.assertIsDisplayed().fetchSemanticsNode().boundsInRoot })
        assertCode(compose.onNodeWithContentDescription("QR-код адреса"), cell.address)
        capture("dark")

        compose.onNodeWithText("Скопировать адрес").performClick()
        assertEquals(cell.address, copied)
        checkShare(cell.address, "USDT")

        compose.onNodeWithContentDescription("Назад").performClick()
        assertTrue(back)
    }

    @Test
    fun expandedCodeCanBeCopiedAndDismissed() {
        show()
        waitForCode()
        compose.onNodeWithContentDescription("QR-код адреса").performClick()

        val dialog = hasAnyAncestor(isDialog())
        val zoom = compose.onNode(hasContentDescription("QR-код адреса") and dialog)
        zoom.assertIsDisplayed()
        assertCode(zoom, cell.address)
        capture("zoom", compose.onNode(isDialog()))

        compose.onNode(hasText("Скопировать адрес") and dialog).performClick()
        assertEquals(cell.address, copied)
        compose.onNode(isDialog()).assertDoesNotExist()

        compose.runOnIdle { dark = true }
        compose.onNodeWithContentDescription("QR-код адреса").performClick()
        assertCode(zoom, cell.address)
        capture("zoom-dark", compose.onNode(isDialog()))
        compose.onNodeWithContentDescription("Закрыть").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun switchingCellsReplacesCodeAndShareTextAndMissingAddressHidesActions() {
        show()
        waitForCode()

        val main = cell.copy(
            id = 1, address = "TFeKTgUkV4ivBhWhzpGaH4dvaThongKRTn",
            isGeneralAddress = true, sotIndex = 0, sotDerivationIndex = 0,
        )
        compose.runOnIdle { state = ReceiveState.Ready(main, "Wallet 2", "TRX") }
        waitForCode()

        compose.onNodeWithText("Главная сота").assertIsDisplayed()
        compose.onNodeWithContentDescription(cell.address).assertDoesNotExist()
        assertCode(compose.onNodeWithContentDescription("QR-код адреса"), main.address)
        checkShare(main.address, "TRX")

        compose.runOnIdle { state = ReceiveState.Unavailable }
        compose.onNodeWithContentDescription("QR-код адреса").assertDoesNotExist()
        compose.onNodeWithText("Скопировать адрес").assertDoesNotExist()
        compose.onNodeWithContentDescription("Поделиться адресом").assertDoesNotExist()
    }

    @Test
    fun narrowScreenKeepsCodeReadableAndActionsReachable() {
        state = ReceiveState.Ready(cell, "Кошелёк с очень длинным названием в одну строку", "USDT")
        show(Modifier.size(320.dp, 600.dp), fontScale = 1.3f)
        waitForCode()

        assertCode(compose.onNodeWithContentDescription("QR-код адреса"), cell.address)
        compose.onNodeWithText("Скопировать адрес").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Получить").assertIsDisplayed()
        capture("compact")
        compose.onNodeWithText("Скопировать адрес").performClick()
        assertEquals(cell.address, copied)
    }

    @Test
    fun launcherHasDayNightAndThemedLayers() {
        for (night in listOf(false, true)) {
            val configuration = Configuration(compose.activity.resources.configuration)
            val mode = if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            configuration.uiMode = (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or mode

            val context = compose.activity.createConfigurationContext(configuration)
            val icon = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
            assertTrue(context.getDrawable(R.mipmap.ic_launcher_round) is AdaptiveIconDrawable)
            if (Build.VERSION.SDK_INT >= 33) assertNotNull(icon.monochrome)

            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            for (layer in listOf(icon.background, icon.foreground)) {
                layer.setBounds(-107, -107, 619, 619)
                layer.draw(canvas)
            }

            val center = bitmap.getPixel(256, 256)
            assertEquals(255, Color.alpha(center))
            assertEquals(night, Color.blue(center) < 100)
            assertTrue(Color.green(bitmap.getPixel(256, 200)) > Color.green(center) + 60)
            save(if (night) "icon-dark" else "icon-light", bitmap)
        }
    }

    @Test
    fun navigationLoadsTheOwningWalletAndCopiesTheUnformattedAddress() {
        openRoute(cell)

        waitForCode()
        compose.onNodeWithText("Сота 2").assertIsDisplayed()
        compose.onNodeWithText("Wallet 1").assertIsDisplayed()
        assertCode(compose.onNodeWithContentDescription("QR-код адреса"), cell.address)
        compose.onNodeWithText("Скопировать адрес").performClick()

        compose.runOnIdle {
            val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
            assertEquals(cell.address, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
        }
    }

    @Test
    fun invalidChecksumCannotBeDisplayedOrShared() {
        openRoute(cell.copy(address = cell.address.dropLast(1) + "8"))

        compose.onNodeWithText("Адрес недоступен. Выберите соту заново.").assertIsDisplayed()
        compose.onNodeWithContentDescription("QR-код адреса").assertDoesNotExist()
        compose.onNodeWithText("Скопировать адрес").assertDoesNotExist()
        compose.onNodeWithContentDescription("Поделиться адресом").assertDoesNotExist()
    }

    private fun openRoute(stored: WalletAddressLocal) {
        val addresses = Mockito.mock(AddressLocalRepository::class.java)
        val wallets = Mockito.mock(WalletProfileLocalRepository::class.java)
        runBlocking {
            Mockito.`when`(addresses.getById(cell.id)).thenReturn(stored)
            Mockito.`when`(wallets.getNameById(cell.walletId)).thenReturn("Wallet 1")
        }

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val controller = rememberNavController()
                NavHost(controller, startDestination = WalletReceive(cell.id, "USDT")) {
                    composable<WalletReceive> { entry ->
                        val route = entry.toRoute<WalletReceive>()
                        val model = viewModel {
                            val queries = WalletAddressQueriesImpl(addresses, wallets, AddressUtilitiesImpl())
                            ReceiveViewModel(route.addressId, route.tokenName, queries)
                        }

                        WalletReceiveRoute(
                            addressId = route.addressId,
                            tokenName = route.tokenName,
                            onBack = { controller.navigateUp() },
                            viewModel = model,
                        )
                    }
                }
            }
        }
    }

    private fun show(modifier: Modifier = Modifier, fontScale: Float = 1f) {
        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, dark) {
                val density = Density(LocalDensity.current.density, fontScale)

                Scaffold(modifier.testTag("wallet"), bottomBar = { WalletBottomBar(BottomBarTab.Profile) {} }) { padding ->
                    CompositionLocalProvider(
                        LocalBottomPadding provides padding.calculateBottomPadding().value,
                        LocalDensity provides density,
                    ) {
                        CustomScaffoldWallet(headerHeight = 560.dp) { bottomPadding ->
                            ReceiveScreen(
                                state = state,
                                bottomPadding = bottomPadding.dp,
                                onBack = { back = true },
                                onCopy = { copied = it },
                                onShare = { address, token -> shared = receiveShareIntent(address, token) },
                            )
                        }
                    }
                }
            }
        }
    }

    private fun waitForCode() {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithContentDescription("QR-код адреса").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun checkShare(address: String, token: String) {
        compose.onNodeWithContentDescription("Поделиться адресом").performClick()
        val preview = hasAnyAncestor(isPopup())
        compose.onNode(hasContentDescription(address) and preview).assertIsDisplayed()
        assertCode(compose.onNode(hasContentDescription("QR-код адреса") and preview), address)
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            save(if (dark) "share-dark" else "share", screenshot)
        }

        compose.onNodeWithContentDescription("Поделиться через приложение").performClick()
        val intent = requireNotNull(shared)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        val lines = requireNotNull(intent.getStringExtra(Intent.EXTRA_TEXT)).lines()
        assertTrue(lines.first().contains(token))
        assertEquals(address, lines[1])
    }

    private fun assertCode(node: SemanticsNodeInteraction, address: String) {
        // Проверяем отрисованный код вместе с логотипом, полями и масштабированием.
        val image = node.captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(image.width * image.height)
        image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
        assertTrue(pixels.count { Color.blue(it) > 160 && Color.red(it) < 110 } > pixels.size / 200)

        val source = RGBLuminanceSource(image.width, image.height, pixels)
        val result = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)))
        assertEquals(address, result.text)
    }

    private fun capture(name: String, node: SemanticsNodeInteraction = compose.onNodeWithTag("wallet")) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") == "true") {
            save(name, node.captureToImage().asAndroidBitmap())
        }
    }

    private fun save(name: String, bitmap: Bitmap) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return

        File(compose.activity.cacheDir, "receive-$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
