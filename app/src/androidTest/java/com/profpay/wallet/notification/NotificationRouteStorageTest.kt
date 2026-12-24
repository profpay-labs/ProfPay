package com.profpay.wallet.notification

import android.content.Intent
import androidx.compose.foundation.pager.PagerState
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.createGraph
import androidx.navigation.toRoute
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.ACTIVE_WALLET_SELECTION_MIGRATION
import com.profpay.core.database.AML_PAYMENT_IDENTITY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_HISTORY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_RETRY_MIGRATION
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.BALANCE_RETRY_MIGRATION
import com.profpay.core.database.INCOMING_PUSH_MIGRATION
import com.profpay.core.database.NOTIFICATION_TARGET_MIGRATION
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.security.biometric.BiometricLoginKey
import com.profpay.core.security.lock.AppLockManager
import com.profpay.data.market.repository.local.ExchangeRatesLocalRepositoryImpl
import com.profpay.data.transfer.repository.NotificationRepository
import com.profpay.data.wallet.repository.local.TransactionLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.WalletProfileLocalRepositoryImpl
import com.profpay.domain.config.repository.BiometricSettingsRepository
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.security.repository.PinMatch
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.feature.auth.presentation.model.LockState
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import com.profpay.feature.auth.presentation.model.PinUiState
import com.profpay.feature.transfer.presentation.details.TXDetailsViewModel
import com.profpay.feature.transfer.presentation.details.TransactionDetailsState
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.wallet.presentation.navigation.Route
import com.profpay.wallet.presentation.navigation.navigateToNotification
import com.profpay.wallet.presentation.navigation.walletTabNavGraph
import java.math.BigInteger
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.mockito.Mockito

class NotificationRouteStorageTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule
    val migrations = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun coldPrivateTapRequiresTheMainPinAndWaitsForTheExactWalletAndLog(): Unit = runBlocking {
        val name = "notification-${UUID.randomUUID()}"
        val hash = "a".repeat(64)
        val key = "$hash:log:2"
        val notice = ShownNotification(key, NotificationTransferHint(walletId = 2L, recipient = "destination", token = "USDT"))

        try {
            withDatabase(name) { db ->
                db.getWalletProfileDao().insert(WalletProfileEntity(1L, "Other", byteArrayOf(1), byteArrayOf(2)))
                db.getWalletProfileDao().insert(WalletProfileEntity(2L, "Target", byteArrayOf(1), byteArrayOf(2)))
                val other = db.getAddressDao().insert(address(1L, "other"))
                db.getAddressDao().insert(address(2L, "destination"))
                db.getTransactionsDao().insertRow(transfer(hash, "log:2", 1L, other, "other"))
                assertTrue(db.getWalletSyncDao().claim(notice) > 0L)
            }

            val pins = Mockito.mock(PinManager::class.java)
            val mainPin = Random.nextInt(1_000, 9_999).toString()
            val wrongPin = (mainPin.toInt() + 1).toString()
            Mockito.`when`(pins.hasPin()).thenReturn(true)
            Mockito.`when`(pins.login(mainPin)).thenReturn(PinMatch.Current)
            Mockito.`when`(pins.login(wrongPin)).thenReturn(PinMatch.Denied)

            val lock = AppLockManager(pins)
            val pin = PinLockViewModel(
                pinManager = pins,
                appLockManager = lock,
                io = Dispatchers.IO,
                biometrics = Mockito.mock(BiometricSettingsRepository::class.java),
                privacy = WalletPrivacy { true },
                biometricKey = BiometricLoginKey(),
            )

            withDatabase(name) { db ->
                val model = NotificationOpenViewModel(NotificationRepository(db), lock)
                val intent = Intent(NotificationUtils.OPEN_PRIVATE_EVENT).putExtra(NotificationUtils.EVENT_KEY, key)
                withContext(Dispatchers.Main.immediate) {
                    model.accept(intent, privateMode = true, requirePin = pin::requireNotificationPin)
                }

                val destinations = Channel<NotificationTarget>(Channel.UNLIMITED)
                val navigation = launch { model.openWhenUnlocked { destinations.trySend(it) } }
                try {
                    withTimeout(5_000) { pin.lockState.first { it == LockState.RequireUnlock } }
                    assertTrue(pin.notificationPinOnly.value)
                    assertTrue(lock.isLocked.value)
                    assertNull(withTimeoutOrNull(200) { destinations.receive() })

                    withContext(Dispatchers.Main.immediate) { pin.validatePin(wrongPin) }
                    withTimeout(5_000) { pin.uiState.first { it == PinUiState.ValidationFailed } }
                    assertNull(withTimeoutOrNull(200) { destinations.receive() })

                    withContext(Dispatchers.Main.immediate) {
                        pin.resetState()
                        pin.validatePin(mainPin)
                    }
                    withTimeout(5_000) { lock.unlockedSession.first { it != null } }
                    assertFalse(pin.notificationPinOnly.value)
                    assertNull(withTimeoutOrNull(300) { destinations.receive() })

                    val recipient = checkNotNull(db.getAddressDao().getAddressEntityByAddress("destination")?.addressId)
                    db.getTransactionsDao().insertRow(transfer(hash, "log:0", 2L, recipient, "destination"))
                    assertNull(withTimeoutOrNull(200) { destinations.receive() })
                    val transactions = db.getTransactionsDao()
                    transactions.insertRow(transfer(hash, "log:2", 2L, recipient, "destination"))
                    val expected = transactions.events(hash, 2L).single { it.eventKey == "log:2" }
                    val expectedId = checkNotNull(expected.transactionId)

                    val target = withTimeout(5_000) { destinations.receive() }
                    assertEquals(NotificationTarget.Transfer(expectedId), target)

                    val route = withContext(Dispatchers.Main.immediate) {
                        val navigationController = NavHostController(context).apply {
                            navigatorProvider.addNavigator(ComposeNavigator())
                        }
                        navigationController.graph = navigationController.createGraph(startDestination = Route.Wallet) {
                            walletTabNavGraph(navigationController, PagerState { 2 })
                        }

                        navigationController.navigateToNotification(target)
                        checkNotNull(navigationController.currentBackStackEntry).toRoute<TransactionDetails>()
                    }

                    val details = TXDetailsViewModel(
                        wallets = WalletProfileLocalRepositoryImpl(db.getWalletProfileDao()),
                        transactions = TransactionLocalRepositoryImpl(transactions),
                        exchangeRates = ExchangeRatesLocalRepositoryImpl(db.getExchangeRatesDao()),
                        io = Dispatchers.IO,
                        transactionId = route.transactionId,
                        focusAml = route.focusAml,
                    )
                    val opened = withTimeout(5_000) {
                        details.state.filterIsInstance<TransactionDetailsState.Ready>().first()
                    }

                    assertEquals(expectedId, opened.transaction.id)
                    assertEquals(2L, opened.transaction.walletId)
                    assertEquals("Target", opened.walletName)

                    lock.lock()
                    lock.unlock()
                    assertNull(withTimeoutOrNull(200) { destinations.receive() })
                } finally {
                    navigation.cancelAndJoin()
                }
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun migrationKeepsOlderNotificationKeysReadable(): Unit = runBlocking {
        val name = "notification-upgrade-${UUID.randomUUID()}"
        val key = "test-tx:log:0"

        try {
            migrations.createDatabase(name, 8).use { db ->
                db.execSQL("INSERT INTO shown_notifications (eventId) VALUES (?)", arrayOf(key))
            }
            migrations.runMigrationsAndValidate(
                name, 15, true, NOTIFICATION_TARGET_MIGRATION, ACTIVE_WALLET_SELECTION_MIGRATION,
                INCOMING_PUSH_MIGRATION, BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
            ).close()

            withDatabase(name) { db ->
                val sync = db.getWalletSyncDao()
                assertEquals(ShownNotification(key), sync.shownNotification(key))
                assertEquals(-1L, sync.claim(ShownNotification(key, NotificationTransferHint(walletId = 4L))))
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private fun address(walletId: Long, value: String) =
        AddressEntity(null, walletId, "Tron", value, "public-$walletId", true, 0, 0)

    private fun transfer(hash: String, eventKey: String, wallet: Long, recipientId: Long, recipient: String) =
        TransactionEntity(
            txId = hash,
            eventKey = eventKey,
            senderAddressId = null,
            receiverAddressId = recipientId,
            senderAddress = "sender",
            receiverAddress = recipient,
            walletId = wallet,
            tokenName = "USDT",
            amount = BigInteger.TEN,
            timestamp = 1L,
            status = "Success",
            type = 0,
            statusCode = 1,
        )

    private suspend fun withDatabase(name: String, test: suspend (AppDatabase) -> Unit) {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()

        try {
            test(db)
        } finally {
            db.close()
        }
    }
}
