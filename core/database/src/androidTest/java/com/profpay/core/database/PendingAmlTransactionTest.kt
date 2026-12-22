package com.profpay.core.database

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingAmlTransactionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun lostResponseBlocksAnotherPaymentAfterTheOldTimeoutAndDatabaseReopen(): Unit = runBlocking {
        val name = "aml-reservation-${UUID.randomUUID()}"
        val payment = PendingAmlTransactionEntity(txid = "original", timestamp = 1L, ttlMillis = 1L)

        try {
            val first = withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { database ->
                database.getPendingAmlTransactionDao().reservePayment(payment, automatic = false)
            }
            assertTrue(first > 0)

            withDatabase(Room.databaseBuilder(context, AppDatabase::class.java, name).build()) { database ->
                val dao = database.getPendingAmlTransactionDao()
                assertEquals(first, dao.blockingPaymentId("original"))
                assertNull(dao.blockingPaymentId("other"))
                assertEquals(-1L, dao.reservePayment(payment, automatic = false))

                dao.markAsSuccessful(payment.txid)
                dao.markAsError(first)
                assertEquals(first, dao.blockingPaymentId(payment.txid))
                assertEquals(-1L, dao.reservePayment(payment, automatic = false))
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun aConfirmedFailureReleasesOnlyTheObservedAttempt(): Unit = runBlocking {
        withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { database ->
            val dao = database.getPendingAmlTransactionDao()
            val payment = PendingAmlTransactionEntity(txid = "original")
            val first = dao.reservePayment(payment, automatic = false)
            dao.markAsError(first)
            assertNull(dao.blockingPaymentId(payment.txid))

            val reserved = List(3) { async { dao.reservePayment(payment, automatic = false) } }.awaitAll()
            val second = reserved.single { it > 0 }
            dao.markAsError(first)

            assertEquals(second, dao.blockingPaymentId(payment.txid))
        }
    }

    @Test
    fun oneHashCanTrackDifferentRecipientsWithoutReleasingAnotherPayment() = runBlocking {
        withDatabase(Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()) { db ->
            val dao = db.getPendingAmlTransactionDao()
            val first = PendingAmlTransactionEntity(txid = "shared", address = "first", token = "TRX", paymentTxId = "a")
            val second = first.copy(address = "second", paymentTxId = "b")

            val firstId = dao.reservePayment(first, automatic = false)
            assertEquals(-1L, dao.reservePayment(first, automatic = false))
            val secondId = dao.reservePayment(second, automatic = false)
            dao.markAsError(firstId)

            assertNull(dao.blockingPayment("shared", "first", "TRX"))
            assertEquals(secondId, dao.blockingPayment("shared", "second", "TRX")?.id)
        }
    }

    private suspend fun <T> withDatabase(database: AppDatabase, test: suspend (AppDatabase) -> T): T {
        try {
            return test(database)
        } finally {
            database.close()
        }
    }
}
