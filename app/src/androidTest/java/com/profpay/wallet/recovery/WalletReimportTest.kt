package com.profpay.wallet.recovery

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.HistoryCursor
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.WalletSync
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.KeystoreCryptoManager
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.profile.ProfileRecoveryFile
import com.profpay.core.tron.impl.AddressUtilitiesImpl
import com.profpay.core.tron.model.AddressGenerateResult
import com.profpay.data.wallet.local.ActiveWalletManagerImpl
import com.profpay.data.wallet.operation.RevealWalletSeedOperation
import com.profpay.data.wallet.repository.WalletCreationRepositoryImpl
import com.profpay.data.wallet.repository.WalletGenerationRepositoryImpl
import com.profpay.data.wallet.repository.local.AddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.CentralAddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.ReserveKeyStorage
import com.profpay.data.wallet.repository.local.WalletProfileLocalRepositoryImpl
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.user.repository.UserRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.usecase.SaveOnboardingWallet
import com.profpay.feature.onboarding.operation.WalletOnboarding
import com.profpay.feature.onboarding.presentation.model.WalletAddedViewModel
import com.profpay.feature.onboarding.presentation.recovery.RecoveryConfirmationRoute
import com.profpay.feature.onboarding.presentation.recovery.activeCellAddresses
import com.profpay.feature.onboarding.presentation.recovery.input.RecoverWalletRoute
import com.profpay.feature.onboarding.presentation.recovery.input.RecoverWalletViewModel
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileDialog
import com.profpay.wallet.presentation.ui.theme.WalletNavigationBottomBarTheme
import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class WalletReimportTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val wallets = db.getWalletProfileDao()
    private val addresses = db.getAddressDao()
    private val history = db.getTransactionsDao()
    private val api = AddressUtilitiesImpl()
    private val crypto = KeystoreCryptoManager()
    private val createdAliases = mutableListOf<String>()

    private val remote = Mockito.mock(WalletRepository::class.java)
    private val users = Mockito.mock(UserRepository::class.java)
    private val profiles = Mockito.mock(ProfileLocalRepository::class.java)
    private val generator = WalletGenerationRepositoryImpl(
        api, remote, addresses, wallets, crypto, NetworkMonitor(context), Dispatchers.IO,
    )
    private val creation = WalletCreationRepositoryImpl(profiles, crypto, db, api, remote, Dispatchers.IO)

    @After
    fun close() {
        db.close()
        createdAliases.forEach(crypto::deleteKey)
        Mockito.verifyNoInteractions(remote, users, profiles)
    }

    @Test
    fun managementReadsTheSelectedPhraseLocallyWithoutContactingServices() = runBlocking {
        val (id, generated) = addWallet()
        val (otherId, other) = addWallet()
        val selection = MutableStateFlow(ActiveWalletManager.Selection(id))
        val active = Mockito.mock(ActiveWalletManager::class.java)
        Mockito.`when`(active.activeWalletSelection).thenReturn(selection)
        val lock = AppLockManager(Mockito.mock(PinManager::class.java))
        val reveal = RevealWalletSeedOperation(
            WalletProfileLocalRepositoryImpl(wallets),
            AddressLocalRepositoryImpl(addresses),
            active,
            lock,
            crypto,
            api,
            Dispatchers.IO,
        )

        lock.unlock()
        val firstAccess = requireNotNull(reveal.access.first())

        // Сравниваем без вывода слов в сообщение об ошибке.
        assertTrue(reveal(firstAccess) == generated.mnemonicPhrase)

        selection.value = ActiveWalletManager.Selection(otherId)
        assertNull(reveal(firstAccess))
        assertTrue(reveal(requireNotNull(reveal.access.first())) == other.mnemonicPhrase)
    }

    @Test
    fun lastWalletReimportsWithTheSameIdReserveAndHistory() = runBlocking {
        val (id, generated) = addWallet()
        val active = selectionManager()
        active.setActiveWallet(id)

        val before = addresses.getWalletAddresses(id)
        val root = before.single { it.isGeneralAddress }
        val reserve = CentralAddressLocalRepositoryImpl(
            db.getCentralAddressDao(),
            ReserveKeyStorage(crypto, api),
            AddressLocalRepositoryImpl(addresses),
            Mockito.mock(PrivateKeyProvider::class.java),
            Dispatchers.IO,
        )
        val system = api.generateSingleAddress()
        createdAliases += "profpay.reserve.v1:" + system.address
        val reserveId = reserve.insert(
            CentralAddressLocal(address = system.address, publicKey = system.publicKey, privateKey = system.privateKey),
        )

        val transfer = TransactionEntity(
            txId = "a".repeat(64), walletId = id, receiverAddressId = root.addressId,
            senderAddressId = null, senderAddress = system.address, receiverAddress = root.address,
            type = 0, statusCode = 1, tokenName = "TRX", amount = BigInteger.TEN, timestamp = 1000,
            status = "Success",
        )
        history.insertRow(transfer)
        val originalHistory = history.events(transfer.txId, id)

        generator.recoverWalletFromMnemonic(generated.mnemonicPhrase)
        assertTrue(generator.recoveryResult.first() is RecoveryResult.RepeatingMnemonic)

        active.deleteWallet(id)
        assertEquals(ActiveWalletManager.NO_WALLET_ID, active.activeWalletId)
        assertNull(wallets.getWalletNameById(id))
        assertTrue(reserve.get()?.privateKey == system.privateKey)
        assertEquals(originalHistory, history.events(transfer.txId, id))

        val restoredSelection = selectionManager()
        restoredSelection.restoreSelection()
        assertEquals(ActiveWalletManager.NO_WALLET_ID, restoredSelection.activeWalletId)
        val enrollment = Mockito.mock(WalletEnrollment::class.java)
        val onboarding = WalletOnboarding(
            SaveOnboardingWallet(enrollment, creation),
            restoredSelection,
            ProfileRecoveryFile(Dispatchers.IO),
            WalletDocumentAccess(restoredSelection, AppLockManager(Mockito.mock(PinManager::class.java))),
        )

        val local = prepare(generated)
        assertEquals(id, local.walletId)
        assertEquals(WalletOnboarding.NextStep.Ready, onboarding.restore(local))

        assertEquals(id, restoredSelection.activeWalletId)
        assertEquals(before, addresses.getWalletAddresses(id))
        assertEquals(originalHistory, history.events(transfer.txId, id))
        assertEquals(reserveId, reserve.get()?.id)
        assertTrue(reserve.get()?.privateKey == system.privateKey)
        assertReadable(id, generated)

        generator.recoverWalletFromMnemonic(generated.mnemonicPhrase)
        assertTrue(generator.recoveryResult.first() is RecoveryResult.RepeatingMnemonic)
        assertEquals(1, wallets.getWalletsCount())
        Mockito.verifyNoInteractions(enrollment)
    }

    @Test
    fun reimportKeepsBothSidesOfTransferArchivedCellsBalancesAndHistoryPosition() = runBlocking {
        val (id, generated) = addWallet()
        val (other, second) = addWallet()
        wallets.updateNameById(other, "Другой")

        val archived = addresses.getWalletAddresses(id)[1]
        val archivedId = requireNotNull(archived.addressId)
        addresses.updateSotIndexByAddressId(-1, archivedId)

        val next = api.deriveKeyAtIndex(generated.addressesWithKeysForM.entropy, 7L)
        addresses.insert(
            archived.copy(
                addressId = null,
                address = requireNotNull(api.publicKeyToAddress(next.publicKeyBytes)),
                publicKey = next.publicKeyHex,
                sotDerivationIndex = 7,
            ),
        )

        val before = addresses.getWalletAddresses(id)
        val otherBefore = addresses.getWalletAddresses(other)
        val root = before.first().address
        val destination = otherBefore.first()
        val otherCipher = wallets.getWalletCipherData(other)

        val amount = BigInteger.valueOf(123_456_789L)
        db.getTokenDao().updateTronBalanceViaId(amount, archivedId, "USDT")
        val balance = addresses.getAddressWithTokensFlow(archivedId, "Tron").first()

        val transfer = TransactionEntity(
            txId = "a".repeat(64), eventKey = "log:0", walletId = id,
            senderAddressId = archivedId, receiverAddressId = destination.addressId,
            senderAddress = archived.address, receiverAddress = destination.address,
            type = 1, statusCode = 1, tokenName = "USDT", amount = amount, timestamp = 1000,
            status = "Success", isProcessed = true, incomingClaimed = true,
        )

        history.insertRow(transfer)
        history.insertRow(transfer.copy(walletId = other, type = 0))
        history.saveHistoryPosition(HistoryCursor(archived.address, 1234L))
        db.getWalletSyncDao().save(WalletSync(root, 789L, false))

        val sent = history.events(transfer.txId, id)
        val received = history.events(transfer.txId, other)

        val active = selectionManager()
        repeat(2) {
            active.setActiveWallet(id)
            active.deleteWallet(id)
            assertEquals(other, active.activeWalletId)
            assertEquals(listOf(other), addresses.getGeneralAddresses().map { it.walletId })
            assertEquals(received, history.events(transfer.txId, other))

            val local = prepare(generated)
            val visible = local.activeCellAddresses()

            assertEquals((0..6).toList(), visible.keys.toList())
            assertEquals(before.single { it.sotDerivationIndex == 7 }.address, visible[1])
            assertTrue(archived.address !in visible.values)

            creation.restoreDeletedWallet(local)

            assertEquals(other, active.activeWalletId)
            assertEquals(before, addresses.getWalletAddresses(id))
            assertEquals(otherBefore, addresses.getWalletAddresses(other))
            assertEquals(2, wallets.getWalletsCount())
            assertEquals("Другой", wallets.getWalletNameById(other))
            assertTrue(otherCipher == wallets.getWalletCipherData(other))

            assertEquals(sent, history.events(transfer.txId, id))
            assertEquals(received, history.events(transfer.txId, other))
            assertEquals(balance, addresses.getAddressWithTokensFlow(archivedId, "Tron").first())

            assertEquals(1234L, history.historyPosition(archived.address))
            assertEquals(789L, db.getWalletSyncDao().lastSuccess(root))

            assertReadable(id, generated)
            assertReadable(other, second)
        }
    }

    @Test
    fun anUnrelatedCellBlocksRecoveryWithoutChangingEitherWallet() = runBlocking {
        val (id, generated) = addWallet()
        val (other, second) = addWallet()

        val foreign = api.deriveKeyAtIndex(second.addressesWithKeysForM.entropy, 7L)
        addresses.insert(
            addresses.getWalletAddresses(id)[1].copy(
                addressId = null, address = requireNotNull(api.publicKeyToAddress(foreign.publicKeyBytes)),
                publicKey = foreign.publicKeyHex, sotDerivationIndex = 7, sotIndex = -1,
            ),
        )

        wallets.deleteWalletProfile(id)
        val original = addresses.getWalletAddresses(id)

        generator.recoverWalletFromMnemonic(generated.mnemonicPhrase)

        assertTrue(generator.recoveryResult.first() is RecoveryResult.Error)
        assertNull(wallets.getWalletNameById(id))
        assertEquals(original, addresses.getWalletAddresses(id))
        assertReadable(other, second)
    }

    @Test
    fun changedSnapshotCannotBeRestored() = runBlocking {
        val (id, generated) = addWallet()
        wallets.deleteWalletProfile(id)

        val pending = prepare(generated)
        addresses.updateSotIndexByAddressId(-1, pending.addresses[1].id)

        val failure = runCatching { creation.restoreDeletedWallet(pending) }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertNull(wallets.getWalletNameById(id))
        assertEquals(-1, addresses.getWalletAddresses(id)[1].sotIndex.toInt())
    }

    @Test
    fun twoConcurrentConfirmationsCannotReplaceTheRestoredProfile() = runBlocking {
        val (id, generated) = addWallet()
        wallets.deleteWalletProfile(id)
        val local = prepare(generated)

        val results = List(2) {
            async(Dispatchers.IO) {
                try {
                    creation.restoreDeletedWallet(local)
                    true
                } catch (_: IllegalStateException) {
                    false
                }
            }
        }.awaitAll()

        assertEquals(1, results.count { it })
        assertEquals(1, wallets.getWalletsCount())
        assertReadable(id, generated)
    }

    @Test
    fun confirmationCanBeCancelledAndOnlySavesTheNextExplicitSubmission() {
        val (id, generated) = runBlocking { addWallet() }
        runBlocking { wallets.deleteWalletProfile(id) }

        val active = Mockito.mock(ActiveWalletManager::class.java)
        Mockito.`when`(active.hasActiveWallet()).thenReturn(true)
        lateinit var form: RecoverWalletViewModel

        compose.setContent {
            WalletNavigationBottomBarTheme(compose.activity, false) {
                val controller = rememberNavController()
                NavHost(controller, startDestination = "input") {
                    composable("input") {
                        form = viewModel { RecoverWalletViewModel(generator) }
                        RecoverWalletRoute(
                            goToRecoveringWalletAdding = { controller.navigate("confirm") },
                            viewModel = form,
                            goToBack = { controller.navigateUp() },
                        )
                    }

                    composable("confirm") {
                        val added = viewModel {
                            val lock = AppLockManager(Mockito.mock(PinManager::class.java)).apply { unlock() }
                            val documentAccess = WalletDocumentAccess(active, lock)
                            val onboarding = WalletOnboarding(
                                SaveOnboardingWallet(Mockito.mock(WalletEnrollment::class.java), creation),
                                active,
                                ProfileRecoveryFile(Dispatchers.IO),
                                documentAccess,
                            )

                            WalletAddedViewModel(onboarding, documentAccess)
                        }

                        RecoveryConfirmationRoute(
                            profileFileDialog = { file, dismiss, confirm ->
                                ProfileRecoveryFileDialog(dismiss = dismiss, fileToOpen = file, confirm = confirm)
                            },
                            goToHome = { controller.navigate("wallets") },
                            goToBack = { controller.navigateUp() },
                            viewModel = viewModel { RecoverWalletViewModel(generator) },
                            added = added,
                        )
                    }

                    composable("wallets") { Text("Кошельки") }
                }
            }
        }

        // Не вводим слова через клавиатуру тестового устройства.
        compose.runOnIdle { form.recoverWallet(generated.mnemonicPhrase) }
        waitForText("Кошелёк найден")

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription("Далее").assertIsDisplayed()

        assertNull(runBlocking { wallets.getWalletNameById(id) })
        assertTrue(generator.recoveryResult.value == RecoveryResult.Empty)

        compose.runOnIdle { form.recoverWallet(generated.mnemonicPhrase) }
        waitForText("Кошелёк найден")

        compose.onNodeWithContentDescription("Восстановить кошелёк").performTouchInput {
            swipe(Offset(centerY, centerY), centerRight - Offset(centerY, 0f), durationMillis = 420)
        }

        waitForText("Кошельки")
        assertTrue(generator.recoveryResult.value == RecoveryResult.Empty)
        runBlocking { assertReadable(id, generated) }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    @Suppress("UNCHECKED_CAST")
    private fun selectionManager(): ActiveWalletManagerImpl {
        val preferences = Mockito.mock(DataStore::class.java) as DataStore<Preferences>
        Mockito.`when`(preferences.data).thenReturn(flowOf(emptyPreferences()))

        return ActiveWalletManagerImpl(preferences, db)
    }

    private suspend fun addWallet(): Pair<Long, AddressGenerateResult> {
        val generated = api.generateAddressAndMnemonic()
        val data = generated.addressesWithKeysForM
        val alias = data.addresses.first().address

        check(!crypto.hasKey(alias))
        createdAliases += alias

        val rows = data.addresses.map {
            WalletAddressesData.AddressData(it.address, it.publicKey, it.indexSot, it.indexDerivationSot)
        }
        val id = creation.insertNewCryptoAddresses(WalletAddressesData(data.entropy, rows))

        return id to generated
    }

    private suspend fun prepare(generated: AddressGenerateResult): RecoveryResult.Success.Local {
        generator.recoverWalletFromMnemonic(generated.mnemonicPhrase)
        val result = generator.recoveryResult.first()

        assertTrue("Deleted wallet was rejected as a duplicate", result is RecoveryResult.Success.Local)

        return result as RecoveryResult.Success.Local
    }

    private suspend fun assertReadable(id: Long, generated: AddressGenerateResult) {
        val cipher = wallets.getWalletCipherData(id)
        val decrypted = crypto.decrypt(addresses.getGeneralAddressByWalletId(id), cipher.iv, cipher.cipherText)
        try {
            assertTrue(decrypted.contentEquals(generated.addressesWithKeysForM.entropy))
        } finally {
            decrypted.fill(0)
        }
    }
}
