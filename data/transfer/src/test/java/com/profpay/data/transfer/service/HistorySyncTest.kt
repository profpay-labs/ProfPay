package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.TransferAttemptDao
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.WalletSync
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.api.ConfirmedTransfer
import com.profpay.data.transfer.api.HistoryApi
import com.profpay.data.transfer.api.HistoryPage
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.math.BigInteger
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class HistorySyncTest {
    private val auth = mockk<WalletAuthProvider>()
    private val api = mockk<HistoryApi>()
    private val store = mockk<HistoryStore>(relaxUnitFun = true)
    private val activation = mockk<SotActivation>(relaxUnitFun = true)
    private val wallets = mockk<WalletCreationRepository>(relaxUnitFun = true)
    private val recovery = mockk<TransferRecovery>()
    private val queue = mockk<WalletSyncDao>()
    private val profiles = mockk<ProfileLocalRepository>()
    private val balances = mockk<TronAddressApi>()
    private val rpcHistory = mockk<TransactionSyncService>()
    private val fallback = mockk<TransactionSyncService.Session>(relaxUnitFun = true)
    private val trx = BalanceRefresh("owner", "first", "TRX", 1)
    private val usdt = BalanceRefresh("owner", "second", "USDT", 2)
    private val page = HistoryPage("owner", emptyList(), false)
    private val reserveTrx = BalanceRefresh("reserve", "reserve", "TRX", 3)
    private lateinit var sync: HistorySync

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any(), any<String>()) } returns 0

        val factory = mockk<RetrofitFactory>()
        val client = mockk<OkHttpClient>()
        val addresses = mockk<AddressLocalRepository>()
        val attempts = mockk<TransferAttemptDao>()
        val db = mockk<AppDatabase>()

        every { factory.createAuthenticatedApi(HistoryApi::class.java) } returns api
        every { client.newBuilder().pingInterval(30, TimeUnit.SECONDS).build() } returns client
        every { client.newWebSocket(any(), any()) } returns mockk(relaxed = true)

        every { auth.getWalletAddress() } returns "owner"
        coEvery { addresses.getGeneralAddressByWalletId(1) } returns "owner"
        coEvery { recovery.reconcile("owner") } returns true
        coEvery { api.page(any()) } returns page
        every { rpcHistory.forWallet(1) } returns fallback
        coEvery { fallback.refresh(any(), any(), any()) } returns 1.minutes

        every { store.sync } returns queue
        coEvery { store.save(any(), any(), any(), any(), any()) } returns false
        every { store.attempts } returns attempts
        every { attempts.partial(any()) } returns flowOf(null)
        every { queue.observe(any()) } returns flowOf(null)
        every { queue.observeCentral() } returns flowOf(null)

        coEvery { store.position("owner") } returns 0L
        coEvery { queue.load("owner") } returns null
        coEvery { queue.central() } returns null
        coEvery { queue.pendingWalletBalances("owner", any()) } returns listOf(trx, usdt)
        coEvery { queue.complete(any(), any()) } returns true

        every { db.getWalletSyncDao() } returns queue
        coEvery { queue.isReady(any(), any()) } returns true
        coEvery { queue.deferBalanceRequest(any(), any(), any(), any()) } returns Unit
        val balanceRefresh = BalanceRefreshSync(db, balances, Dispatchers.Unconfined)
        every { balances.getTrxBalance("first") } returns BigInteger.TEN
        every { balances.getUsdtBalance("second") } returns BigInteger.ONE

        sync = HistorySync(
            factory, client, "https://example.invalid/", auth, store, addresses, balanceRefresh,
            recovery, activation, wallets, profiles, rpcHistory,
        )
    }

    @After
    fun releaseLog() {
        unmockkStatic(Log::class)
    }

    @Test
    fun onlyAnInitializedWalletCanRecoverAmlFromHistory() = runTest {
        coEvery { store.save("owner", 0L, page, 1L, any()) } returns true
        var notifications = 0

        val observer = backgroundScope.launch {
            sync.observe(1, autoAmlSince = { 100L }, onAutomaticAmlQueued = { notifications++ })
        }
        runCurrent()

        coVerify(exactly = 1) { store.save("owner", 0L, page, null, any()) }
        assertEquals(0, notifications)

        coEvery { queue.load("owner") } returns WalletSync("owner", 200L, false)
        advanceTimeBy(60_000)
        runCurrent()

        coVerify(exactly = 1) { store.save("owner", 0L, page, 1L, any()) }
        assertEquals(1, notifications)
        observer.cancelAndJoin()
    }

    @Test
    fun importedReserveUsesItsOwnCursorAndRefreshesTheActiveWallet() = runTest {
        val reserve = HistoryPage("reserve", emptyList(), false)
        configureReserve()
        coEvery { api.page(match { it.after == 17L && it.reserve?.address == "reserve" }) } returns reserve

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.save("reserve", 17L, reserve, any(), any()) }
        coVerify { store.recordHistory("owner", true) }
        coVerify { store.recordBalances("owner", true) }
        coVerify { store.recordReserve("owner", "reserve", true) }
        observer.cancelAndJoin()
    }

    @Test
    fun rejectedReserveDoesNotBlockTheWalletOrAdvanceTheReserveCursor() = runTest {
        val conflict = HttpException(Response.error<HistoryPage>(409, "{}".toResponseBody()))
        configureReserve()
        coEvery { api.page(match { it.reserve != null }) } throws conflict

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordReserve("owner", "reserve", false) }
        coVerify { queue.complete(reserveTrx, BigInteger.TEN) }
        coVerify { store.save("owner", 0L, page, any(), any()) }
        coVerify { queue.complete(usdt, BigInteger.ONE) }
        coVerify { store.recordHistory("owner", true) }
        coVerify(exactly = 0) { store.save("reserve", any(), any(), any(), any()) }
        coVerify(exactly = 0) { activation.resume() }
        coVerify(exactly = 0) { fallback.refresh(any(), any(), any()) }

        val reserve = HistoryPage("reserve", emptyList(), false)
        coEvery { api.page(match { it.after == 17L && it.reserve != null }) } returns reserve

        assertTrue(sync.requestBalanceRefresh(1))
        runCurrent()

        coVerify { store.recordReserve("owner", "reserve", true) }
        coVerify { store.save("reserve", 17L, reserve, any(), any()) }
        coVerify(exactly = 1) { activation.resume() }
        observer.cancelAndJoin()
    }

    @Test
    fun emptyPageStillSynchronizesCellsBeforeTheCursorMoves() = runTest {
        val indices = listOf(1, 7, 3, 4, 5, 6)
        val rotated = page.copy(derivedIndices = indices)
        coEvery { api.page(any()) } returns rotated

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        io.mockk.coVerifyOrder {
            wallets.synchronizeCells(1, "owner", indices)
            store.save("owner", 0L, rotated, any(), any())
        }
        observer.cancelAndJoin()
    }

    @Test
    fun invalidEventRejectsTheEntirePageBeforeSynchronizingCells() = runTest {
        val after = 4L
        val valid = ConfirmedTransfer(5L, "a".repeat(64), "log:0", 3L, 10L, "sender", "owner", "USDT", "1")
        val invalid = page.copy(
            transfers = listOf(valid, valid.copy(id = 6L, txId = "b".repeat(64), amount = "0")),
            derivedIndices = listOf(1, 7, 3, 4, 5, 6),
        )
        coEvery { store.position("owner") } returns after
        coEvery { api.page(match { it.after == after }) } returns invalid

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify(exactly = 1) { api.page(match { it.after == after }) }
        coVerify(exactly = 0) { wallets.synchronizeCells(any(), any(), any()) }
        coVerify(exactly = 0) { store.save(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { activation.resume() }
        coVerify(exactly = 0) { fallback.refresh(any(), any(), any()) }
        coVerify(exactly = 1) { store.recordHistory("owner", false) }
    }

    @Test
    fun nodeAndServerRecoverIndependently() = runTest {
        coEvery { api.page(any()) } throws IOException()

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordHistory("owner", false) }
        coVerify { store.recordBalances("owner", true) }

        coEvery { api.page(any()) } returns page
        every { balances.getTrxBalance("first") } throws TronUnavailableException(IOException())

        sync.requestBalanceRefresh(1)
        runCurrent()

        coVerify { store.recordHistory("owner", true) }
        coVerify { store.recordBalances("owner", false) }

        every { balances.getTrxBalance("first") } returns BigInteger.ONE

        sync.requestBalanceRefresh(1)
        runCurrent()

        coVerify(exactly = 2) { store.recordBalances("owner", true) }
    }

    @Test
    fun failedWalletHistoryDoesNotStopReserveOrBalances() = runTest {
        configureReserve()
        coEvery { api.page(match { it.reserve == null }) } throws IOException()
        coEvery { api.page(match { it.reserve != null }) } returns HistoryPage("reserve", emptyList(), false)

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordHistory("owner", false) }
        coVerify { store.recordBalances("owner", true) }
        coVerify { store.recordReserve("owner", "reserve", true) }
        coVerify(exactly = 0) { activation.resume() }
    }

    @Test
    fun unavailableTronStopsTheForegroundBalancePassBeforeTheReserve() = runTest {
        configureReserve()
        coEvery { api.page(match { it.reserve != null }) } returns HistoryPage("reserve", emptyList(), false)
        every { balances.getTrxBalance("first") } throws TronUnavailableException(IOException())

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        verify(exactly = 0) { balances.getUsdtBalance(any()) }
        verify(exactly = 0) { balances.getTrxBalance("reserve") }
        coVerify(exactly = 0) { queue.deferBalanceRequest(any(), any(), any(), any()) }
        coVerify { store.recordHistory("owner", true) }
        coVerify { store.recordBalances("owner", false) }
        coVerify { store.recordReserve("owner", "reserve", false) }
        observer.cancelAndJoin()
    }

    @Test
    fun reserveRpcFailureLeavesWalletStatusesSuccessful() = runTest {
        configureReserve()
        coEvery { api.page(match { it.reserve != null }) } returns HistoryPage("reserve", emptyList(), false)
        every { balances.getTrxBalance("reserve") } throws TronUnavailableException(IOException())

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordReserve("owner", "reserve", false) }
        coVerify { store.recordHistory("owner", true) }
        coVerify { store.recordBalances("owner", true) }
    }

    @Test
    fun unavailableTransferStatusDoesNotChangeHistoryFreshness() = runTest {
        coEvery { recovery.reconcile("owner") } returns false

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordHistory("owner", true) }
        coVerify { store.recordBalances("owner", true) }
        coVerify(exactly = 0) { activation.resume() }
    }

    @Test
    fun replacedReserveCannotInheritThePreviousAddressStatus() = runTest {
        every { queue.observe(1) } returns flowOf(
            WalletSync("owner", 100, false, 200, true, "old-reserve", 300, true),
        )
        every { queue.observeCentral() } returns flowOf("new-reserve")

        val state = sync.status(1).first()

        assertEquals(100L, state.history.lastSuccessAt)
        assertEquals(200L, state.balances.lastSuccessAt)
        assertTrue(state.balances.unavailable)
        assertNull(state.reserve?.lastSuccessAt)
        assertFalse(requireNotNull(state.reserve).unavailable)
    }

    @Test
    fun localAuthorizationFailureDoesNotStartRpcFallbackOrMoveTheCursor() = runTest {
        coEvery { api.page(any()) } throws WalletRequestAuthorizationRejected()
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordHistory("owner", false) }
        coVerify(exactly = 0) { store.save(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { fallback.refresh(any(), any(), any()) }
        coVerify { store.recordBalances("owner", true) }
    }

    @Test
    fun localPersistenceFailureDoesNotStartRpcFallback() = runTest {
        coEvery { store.save("owner", 0L, page, any(), any()) } throws IOException()
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.recordHistory("owner", false) }
        coVerify(exactly = 0) { fallback.refresh(any(), any(), any()) }
    }

    @Test
    fun rpcFallbackRepeatsDuringApiOutageAndStopsWhenTheApiRecovers() = runTest {
        coEvery { api.page(any()) } throws IOException()
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        advanceTimeBy(61_000L)
        runCurrent()

        coVerify(exactly = 2) { fallback.refresh(true, null, any()) }
        coVerify(exactly = 0) { store.save(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { activation.resume() }

        coEvery { api.page(any()) } returns page
        assertTrue(sync.requestBalanceRefresh(1))
        runCurrent()

        coVerify(exactly = 1) { store.save("owner", 0L, page, any(), any()) }
        advanceTimeBy(180_000L)
        runCurrent()
        coVerify(exactly = 2) { fallback.refresh(true, null, any()) }
    }

    @Test
    fun reserveOutageDoesNotScanWalletAndApiRecoveryCancelsTheFallbackRead() = runTest {
        val unavailable = HttpException(Response.error<HistoryPage>(503, "{}".toResponseBody()))
        val reserve = HistoryPage("reserve", emptyList(), false)
        val readStarted = CompletableDeferred<Unit>()
        val readStopped = CompletableDeferred<Unit>()
        configureReserve()
        coEvery { api.page(match { it.reserve != null }) } throws unavailable
        coEvery { fallback.refresh(false, "reserve", any()) } coAnswers {
            readStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                readStopped.complete(Unit)
            }
        }

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        assertTrue(readStarted.isCompleted)
        coVerify(exactly = 0) { fallback.refresh(true, any(), any()) }
        coVerify { store.save("owner", 0L, page, any(), any()) }
        coVerify(exactly = 0) { store.save("reserve", any(), any(), any(), any()) }

        coEvery { api.page(match { it.reserve != null }) } returns reserve
        advanceTimeBy(60_000L)
        runCurrent()

        assertTrue(readStopped.isCompleted)
        coVerify { store.save("reserve", 17L, reserve, any(), any()) }
    }

    @Test
    fun pullDuringBackgroundSyncRunsOnceAndWaitsForBothBalances() = runTest {
        val response = CompletableDeferred<HistoryPage>()
        coEvery { api.page(any()) } coAnswers { response.await() }

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        assertTrue(sync.requestBalanceRefresh(1))
        assertFalse(sync.requestBalanceRefresh(1))
        assertTrue(sync.status(1).first().refreshing)
        assertFalse(sync.status(2).first().refreshing)

        coVerify(exactly = 1) { store.requestBalances("owner", 1) }
        verify(exactly = 0) { balances.getTrxBalance(any()) }

        response.complete(page)
        runCurrent()

        assertFalse(sync.status(1).first().refreshing)

        coVerify(exactly = 2) { store.requestBalances("owner", 1) }
        coVerify(exactly = 2) { queue.complete(trx, BigInteger.TEN) }
        coVerify(exactly = 2) { queue.complete(usdt, BigInteger.ONE) }
        coVerify(exactly = 2) { store.recordHistory("owner", true) }
    }

    @Test
    fun cancellationReleasesIndicatorWithoutCompletingPendingBalances() = runTest {
        val response = CompletableDeferred<HistoryPage>()
        coEvery { api.page(any()) } coAnswers { response.await() }

        assertTrue(sync.requestBalanceRefresh(1))

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()
        observer.cancelAndJoin()

        assertFalse(sync.status(1).first().refreshing)

        coVerify(exactly = 0) { queue.complete(any(), any()) }
        coVerify(exactly = 0) { store.recordHistory(any(), any()) }
        assertTrue(sync.requestBalanceRefresh(1))
    }

    @Test
    fun switchingWalletMidRefreshNeverWritesTheOldResult() = runTest {
        every { balances.getTrxBalance("first") } answers {
            every { auth.getWalletAddress() } returns "another"
            BigInteger.TEN
        }

        assertTrue(sync.requestBalanceRefresh(1))
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        assertFalse(sync.status(1).first().refreshing)
        verify(exactly = 0) { balances.getUsdtBalance(any()) }
        coVerify(exactly = 0) { queue.complete(any(), any()) }
        coVerify { store.recordHistory("owner", true) }
        coVerify(exactly = 0) { store.recordBalances(any(), any()) }
    }

    @Test
    fun addressFailureDefersOnlyItsTaskAndRefreshesTheWalletAndReserve() = runTest {
        configureReserve()
        coEvery { api.page(match { it.reserve != null }) } returns HistoryPage("reserve", emptyList(), false)
        every { balances.getTrxBalance("first") } throws IllegalArgumentException()

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify(exactly = 1) { queue.deferBalanceRequest("owner", "first", "TRX", any()) }
        coVerify { queue.complete(usdt, BigInteger.ONE) }
        coVerify { queue.complete(reserveTrx, BigInteger.TEN) }
        coVerify { store.recordBalances("owner", false) }
        coVerify { store.recordReserve("owner", "reserve", true) }
        observer.cancelAndJoin()
    }

    private fun configureReserve() {
        coEvery { queue.central() } returns "reserve"
        every { queue.observeCentral() } returns flowOf("reserve")
        coEvery { profiles.getAppId() } returns "installation"
        coEvery { profiles.getDeviceToken() } returns "test"
        coEvery { store.position("reserve") } returns 17L
        coEvery { queue.pendingReserveBalance("owner", "reserve") } returns listOf(reserveTrx)
        every { balances.getTrxBalance("reserve") } returns BigInteger.TEN
    }
}
