package com.profpay.data.transfer.service

import android.os.Looper
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.TokenEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import java.io.IOException
import java.math.BigInteger
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito

class BalanceRefreshQueueTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "balance-retry-${UUID.randomUUID()}"
    private val node = Mockito.mock(TronAddressApi::class.java)
    private lateinit var db: AppDatabase
    private var now = 100_000L

    private val queue get() = db.getWalletSyncDao()

    @Before
    fun setUp(): Unit = runBlocking {
        reopen()
        for (walletId in 1L..2L) {
            db.getWalletProfileDao().insert(WalletProfileEntity(walletId, "Wallet $walletId", byteArrayOf(), byteArrayOf()))
        }
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public-reserve", ""))
        Mockito.`when`(node.getTrxBalance("reserve")).thenReturn(BigInteger.TEN)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun foregroundRefreshReadsTronOffTheMainThread(): Unit = runBlocking {
        val tokenId = addAddress(1, "wallet")
        queue.enqueue(listOf(BalanceRefresh("first", "wallet", "TRX")))
        val target = queue.pending("first").single()
        Mockito.`when`(node.getTrxBalance("wallet")).thenAnswer {
            assertNotSame(Looper.getMainLooper().thread, Thread.currentThread())
            BigInteger.TEN
        }

        val refreshed = withContext(Dispatchers.Main) { refresh().refresh(target) }

        assertTrue(refreshed)
        assertEquals(BigInteger.TEN, db.getTokenDao().balance(tokenId))
        assertTrue(queue.pending("first").isEmpty())
    }

    @Test
    fun deferredBatchLeavesOtherWalletAndSystemTrxReadyAndSurvivesReopening(): Unit = runBlocking {
        val failures = (1..24).map { index ->
            val address = "failing-$index"
            addAddress(1, address)
            Mockito.`when`(node.getTrxBalance(address)).thenThrow(IllegalArgumentException())

            BalanceRefresh("first", address, "TRX")
        }
        val healthyToken = addAddress(2, "healthy")
        Mockito.`when`(node.getTrxBalance("healthy")).thenReturn(BigInteger.TEN)
        queue.enqueue(failures + BalanceRefresh("second", "healthy", "TRX") + reserveTask())

        assertTrue(refresh().drain())

        val failed = queue.pending("first")
        assertEquals(24, failed.size)
        assertTrue(failed.all { it.retryAt == now + 60_000 })
        val original = failed.single { it.address == "failing-1" }
        queue.enqueue(listOf(failures.first()))

        reopen()
        val replaced = queue.pending("first").single { it.address == original.address }
        assertTrue(replaced.id > original.id)
        assertEquals(original.retryAt, replaced.retryAt)
        assertFalse(queue.complete(original, BigInteger.TEN))

        assertFalse(refresh().drain())

        assertEquals(BigInteger.TEN, db.getTokenDao().balance(healthyToken))
        assertEquals(BigInteger.TEN, db.getCentralAddressDao().getCentralAddress()?.balance)
        assertEquals(24, queue.pending("first").size)
        assertTrue(queue.pending("reserve").isEmpty())
        Mockito.verify(node).getTrxBalance("failing-1")

        now = replaced.retryAt
        for (target in failures) {
            Mockito.doReturn(BigInteger.TEN).`when`(node).getTrxBalance(target.address)
        }
        assertFalse(refresh().drain())
        assertTrue(queue.pending("first").isEmpty())
        Mockito.verify(node, Mockito.times(2)).getTrxBalance("failing-1")
    }

    @Test
    fun unavailableTronEndsThePassAndLeavesAllRemainingTasksReady(): Unit = runBlocking {
        val failingToken = addAddress(1, "failing")
        val healthyToken = addAddress(2, "healthy")
        val failure = TronUnavailableException(IOException())
        Mockito.`when`(node.getTrxBalance("failing")).thenAnswer { throw failure }
        Mockito.`when`(node.getTrxBalance("healthy")).thenReturn(BigInteger.TEN)
        queue.enqueue(
            listOf(
                BalanceRefresh("first", "failing", "TRX"),
                BalanceRefresh("second", "healthy", "TRX"),
                reserveTask(),
            ),
        )
        val tasks = queue.pendingForBackground(now, 24)

        assertEquals(failure, runCatching { refresh().drain() }.exceptionOrNull())

        assertEquals(tasks, queue.pendingForBackground(now, 24))
        Mockito.verify(node, Mockito.never()).getTrxBalance("healthy")
        Mockito.verify(node, Mockito.never()).getTrxBalance("reserve")

        Mockito.doReturn(BigInteger.TEN).`when`(node).getTrxBalance("failing")
        assertFalse(refresh().drain())

        assertEquals(BigInteger.TEN, db.getTokenDao().balance(failingToken))
        assertEquals(BigInteger.TEN, db.getTokenDao().balance(healthyToken))
        assertEquals(BigInteger.TEN, db.getCentralAddressDao().getCentralAddress()?.balance)
    }

    private fun reopen() {
        if (::db.isInitialized) db.close()
        db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()
    }

    private suspend fun addAddress(walletId: Long, address: String): Long {
        val id = db.getAddressDao().insert(AddressEntity(null, walletId, "Tron", address, "public-$address", true, 0, 0))

        return db.getTokenDao().insert(TokenEntity(addressId = id, tokenName = "TRX", balance = BigInteger.ONE))
    }

    private fun refresh() = BalanceRefreshSync(db, node, nowMillis = { now }, io = Dispatchers.IO)

    private fun reserveTask() = BalanceRefresh("reserve", "reserve", "TRX")
}
