package com.profpay.data.transfer.service

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.WalletSync
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryFreshnessRoomTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val dao = db.getWalletSyncDao()
    private val store = HistoryStore(db, ConfirmedTransferStore(db))
    private val before = WalletSync(
        owner = "owner",
        lastSuccessAt = 100L,
        unavailable = false,
        balanceLastSuccessAt = 200L,
        reserveAddress = "reserve",
        reserveLastSuccessAt = 300L,
    )

    @After
    fun closeDatabase() = db.close()

    @Test
    fun eachFailureKeepsItsLastSuccessAndLeavesTheOtherResultsUntouched() = runBlocking {
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public", ""))
        dao.save(before)

        store.recordHistory("owner", false)
        assertEquals(before.copy(unavailable = true), dao.load("owner"))

        dao.save(before)
        store.recordBalances("owner", false)
        assertEquals(before.copy(balanceUnavailable = true), dao.load("owner"))

        dao.save(before)
        store.recordReserve("owner", "reserve", false)
        assertEquals(before.copy(reserveUnavailable = true), dao.load("owner"))
    }

    @Test
    fun pendingBalanceTasksOnlyBlockTheirOwnGroupAndRecoveryUpdatesItsTime() = runBlocking {
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public-reserve", ""))
        db.getAddressDao().insert(AddressEntity(null, 7L, "Tron", "owner", "public-owner", true, 0, 0))
        dao.save(before)
        dao.enqueue(listOf(BalanceRefresh("owner", "reserve", "TRX")))

        store.recordBalances("owner", true)
        store.recordReserve("owner", "reserve", true)
        val walletUpdated = checkNotNull(dao.load("owner"))
        assertTrue(checkNotNull(walletUpdated.balanceLastSuccessAt) > 200L)
        assertEquals(300L, walletUpdated.reserveLastSuccessAt)
        assertTrue(walletUpdated.reserveUnavailable)
        assertEquals(100L, walletUpdated.lastSuccessAt)

        val reserve = dao.pendingReserveBalance("owner", "reserve").single()
        dao.remove(reserve.id, "owner")
        dao.enqueue(listOf(BalanceRefresh("owner", "owner", "USDT")))

        store.recordReserve("owner", "reserve", true)
        store.recordBalances("owner", true)
        val reserveUpdated = checkNotNull(dao.load("owner"))
        assertTrue(checkNotNull(reserveUpdated.reserveLastSuccessAt) > 300L)
        assertFalse(reserveUpdated.reserveUnavailable)
        assertTrue(reserveUpdated.balanceUnavailable)
        assertEquals(walletUpdated.balanceLastSuccessAt, reserveUpdated.balanceLastSuccessAt)

        store.recordHistory("owner", true)
        val historyUpdated = checkNotNull(dao.load("owner"))
        assertTrue(checkNotNull(historyUpdated.lastSuccessAt) > 100L)
        assertEquals(reserveUpdated, historyUpdated.copy(lastSuccessAt = 100L))
    }

    @Test
    fun replacedReserveCannotReceiveAResultForThePreviousAddress() = runBlocking {
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("new-reserve", "public", ""))
        dao.save(before)

        store.recordReserve("owner", "reserve", true)
        assertEquals(before, dao.load("owner"))

        store.recordReserve("owner", "new-reserve", false)
        val updated = checkNotNull(dao.load("owner"))
        assertEquals("new-reserve", updated.reserveAddress)
        assertNull(updated.reserveLastSuccessAt)
        assertTrue(updated.reserveUnavailable)
    }
}
