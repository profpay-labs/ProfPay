package com.profpay.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.IncomingPush
import com.profpay.core.database.entities.wallet.ShownNotification
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncomingPushStorageTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext

    @get:Rule
    val migrations = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Test
    fun migrationAndReopeningPreservePendingReceiptsAndDeliveryClaims(): Unit = runBlocking {
        val name = "incoming-push-${UUID.randomUUID()}"
        val hash = "a".repeat(64)
        val oldKey = "old:trx"
        val push =
            IncomingPush(hash, "log:0", "sender", "recipient", "USDT", "2000000", 1, 7, "app", true, 10, 10)

        try {
            migrations.createDatabase(name, 10).use { sql ->
                sql.execSQL("INSERT INTO shown_notifications (eventId) VALUES (?)", arrayOf(oldKey))
            }
            migrations.runMigrationsAndValidate(
                name, 15, true, INCOMING_PUSH_MIGRATION, BALANCE_RETRY_MIGRATION, AUTOMATIC_AML_RETRY_MIGRATION, AML_PAYMENT_IDENTITY_MIGRATION, AUTOMATIC_AML_HISTORY_MIGRATION,
            ).close()

            val id = withDatabase(name) { db ->
                val pushes = db.getIncomingPushDao()
                val inserts = List(3) { async { pushes.enqueue(push) } }.awaitAll()
                val id = inserts.single { it > 0 }
                pushes.defer(id, 50)
                assertFalse(pushes.ready(49, 20).any())
                assertTrue(db.getTransactionsDao().events(hash, 7).isEmpty())
                assertTrue(db.getAutomaticAmlJobDao().jobs(7, 20).isEmpty())

                id
            }

            val notification = ShownNotification("$hash:log:0", pendingDeliveryId = "delivery-id")
            withDatabase(name) { db ->
                val pushes = db.getIncomingPushDao()
                assertEquals(push.copy(id = id, retryAt = 50), pushes.ready(50, 20).single())
                assertEquals(-1L, pushes.enqueue(push))
                assertTrue(pushes.enqueue(push.copy(eventKey = "log:2")) > 0)
                assertTrue(pushes.enqueue(push.copy(amount = "3")) > 0)

                pushes.confirm(id, "log:0")
                db.getWalletSyncDao().claim(notification)
            }

            withDatabase(name) { db ->
                val pushes = db.getIncomingPushDao()
                val ready = pushes.ready(50, 20)
                assertEquals(3, ready.size)
                assertEquals("log:0", ready.single { it.id == id }.verifiedKey)

                val sync = db.getWalletSyncDao()
                assertEquals(ShownNotification(oldKey), sync.shownNotification(oldKey))
                assertEquals(notification, sync.shownNotification(notification.eventId))
                assertEquals(-1L, sync.claim(notification))
                sync.acknowledgeNotification(notification.eventId)
                assertNull(sync.shownNotification(notification.eventId)?.pendingDeliveryId)

                ready.forEach { pushes.remove(it.id) }
                assertFalse(pushes.hasPending())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private suspend fun <T> withDatabase(name: String, test: suspend (AppDatabase) -> T): T {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()

        return try {
            test(db)
        } finally {
            db.close()
        }
    }
}
