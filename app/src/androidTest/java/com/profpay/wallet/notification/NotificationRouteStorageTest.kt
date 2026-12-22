package com.profpay.wallet.notification

import android.content.Intent
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.ACTIVE_WALLET_SELECTION_MIGRATION
import com.profpay.core.database.AML_PAYMENT_IDENTITY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_HISTORY_MIGRATION
import com.profpay.core.database.AUTOMATIC_AML_RETRY_MIGRATION
import com.profpay.core.database.BALANCE_RETRY_MIGRATION
import com.profpay.core.database.INCOMING_PUSH_MIGRATION
import com.profpay.core.database.NOTIFICATION_TARGET_MIGRATION
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.security.repository.PinManager
import com.profpay.wallet.presentation.ui.navigation.Route
import java.math.BigInteger
import java.util.UUID
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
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
    fun coldTapAfterRoomReopenWaitsForItsWalletAndExactLog(): Unit = runBlocking {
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

            val lock = AppLockManager(Mockito.mock(PinManager::class.java))
            withDatabase(name) { db ->
                val repository = NotificationRepository(db)
                val model = NotificationOpenViewModel(repository, lock)
                val intent = Intent(NotificationUtils.OPEN_EVENT).putExtra(NotificationUtils.EVENT_KEY, key)
                model.accept(intent, privateMode = false, requirePin = lock::lock)

                val destinations = Channel<Route>(Channel.UNLIMITED)
                val navigation = launch { model.openWhenUnlocked { destinations.trySend(it) } }
                try {
                    assertNull(withTimeoutOrNull(200) { destinations.receive() })
                    lock.unlock()
                    assertNull(withTimeoutOrNull(300) { destinations.receive() })

                    val recipient = checkNotNull(db.getAddressDao().getAddressEntityByAddress("destination")?.addressId)
                    db.getTransactionsDao().insertRow(transfer(hash, "log:0", 2L, recipient, "destination"))
                    assertNull(withTimeoutOrNull(200) { destinations.receive() })
                    val transactions = db.getTransactionsDao()
                    transactions.insertRow(transfer(hash, "log:2", 2L, recipient, "destination"))
                    val expected = checkNotNull(transactions.events(hash, 2L).single { it.eventKey == "log:2" }.transactionId)
                    assertEquals(Route.TransactionDetails(expected), withTimeout(5_000) { destinations.receive() })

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
