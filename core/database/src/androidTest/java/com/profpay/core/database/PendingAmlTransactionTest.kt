package com.profpay.core.database

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingAmlTransactionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val dao = database.getPendingAmlTransactionDao()

    @After
    fun tearDown() = database.close()

    @Test
    fun onlyUnresolvedRequestsWithinTheirLifetimeArePending() = runBlocking {
        val request = PendingAmlTransactionEntity(txid = "original", timestamp = 1_000L)
        val expiry = request.timestamp + request.ttlMillis
        dao.insert(request)

        assertTrue(dao.isPendingAmlTransactionExists("original", expiry - 1))
        assertFalse(dao.isPendingAmlTransactionExists("other", expiry - 1))
        assertFalse(dao.isPendingAmlTransactionExists("original", expiry))

        dao.insert(request.copy(timestamp = expiry))
        assertTrue(dao.isPendingAmlTransactionExists("original", expiry))
        dao.markAsSuccessful("original")
        assertFalse(dao.isPendingAmlTransactionExists("original", expiry))

        dao.insert(request.copy(timestamp = expiry))
        dao.markAsError("original")
        assertFalse(dao.isPendingAmlTransactionExists("original", expiry))
    }
}
