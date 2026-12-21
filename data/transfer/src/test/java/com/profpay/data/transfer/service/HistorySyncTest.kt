package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.dao.wallet.TransferAttemptDao
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.math.BigInteger
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class HistorySyncTest {
    private val auth = mockk<WalletAuthProvider>()
    private val api = mockk<HistoryApi>()
    private val store = mockk<HistoryStore>(relaxUnitFun = true)
    private val activation = mockk<SotActivation>(relaxUnitFun = true)
    private val wallets = mockk<WalletCreationRepository>(relaxUnitFun = true)
    private val queue = mockk<WalletSyncDao>()
    private val profiles = mockk<ProfileLocalRepository>()
    private val balances = mockk<TronAddressApi>()
    private val rpcHistory = mockk<TransactionSyncService>(relaxUnitFun = true)
    private val trx = BalanceRefresh("owner", "first", "TRX", 1)
    private val usdt = BalanceRefresh("owner", "second", "USDT", 2)
    private val page = HistoryPage("owner", emptyList(), false)
    private lateinit var sync: HistorySync

    @Before
    fun setUp() {
        mockkStatic(Log::class)
        every { Log.w(any(), any<String>()) } returns 0

        val factory = mockk<RetrofitFactory>()
        val client = mockk<OkHttpClient>()
        val addresses = mockk<AddressLocalRepository>()
        val recovery = mockk<TransferRecovery>()
        val attempts = mockk<TransferAttemptDao>()
        val tron = mockk<Tron>()

        every { factory.createAuthenticatedApi(HistoryApi::class.java) } returns api
        every { client.newBuilder().pingInterval(30, TimeUnit.SECONDS).build() } returns client
        every { client.newWebSocket(any(), any()) } returns mockk(relaxed = true)

        every { auth.getWalletAddress() } returns "owner"
        coEvery { addresses.getGeneralAddressByWalletId(1) } returns "owner"
        coEvery { recovery.reconcile("owner") } returns true
        coEvery { api.page(any()) } returns page

        every { store.sync } returns queue
        every { store.attempts } returns attempts
        every { attempts.partial(any()) } returns flowOf(null)
        every { queue.observe(any()) } returns flowOf(null)

        coEvery { store.position("owner") } returns 0L
        coEvery { queue.central() } returns null
        coEvery { queue.pending("owner") } returns listOf(trx, usdt)
        coEvery { queue.complete(any(), any()) } returns true

        every { tron.addressUtilities } returns balances
        every { balances.getTrxBalance("first") } returns BigInteger.TEN
        every { balances.getUsdtBalance("second") } returns BigInteger.ONE

        sync = HistorySync(
            factory, client, "https://example.invalid/", auth, store, addresses, tron,
            recovery, activation, wallets, profiles, rpcHistory,
        )
    }

    @After
    fun releaseLog() {
        unmockkStatic(Log::class)
    }

    @Test
    fun importedReserveUsesItsOwnCursorAndRefreshesTheActiveWallet() = runTest {
        val reserve = HistoryPage("reserve", emptyList(), false)
        coEvery { queue.central() } returns "reserve"
        coEvery { profiles.getAppId() } returns "installation"
        coEvery { profiles.getDeviceToken() } returns "test"
        coEvery { store.position("reserve") } returns 17L
        coEvery { api.page(match { it.after == 17L && it.reserve?.address == "reserve" }) } returns reserve

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.save("reserve", 17L, reserve, balanceOwner = "owner") }
        coVerify { store.finish("owner", true) }
        observer.cancelAndJoin()
    }

    @Test
    fun rejectedReserveDoesNotBlockTheWalletOrAdvanceTheReserveCursor() = runTest {
        val conflict = HttpException(Response.error<HistoryPage>(409, "{}".toResponseBody()))
        coEvery { queue.central() } returns "reserve"
        coEvery { profiles.getAppId() } returns "installation"
        coEvery { profiles.getDeviceToken() } returns "test"
        coEvery { store.position("reserve") } returns 17L
        coEvery { api.page(match { it.reserve != null }) } throws conflict

        val observer = backgroundScope.launch { sync.observe(1) }
        runCurrent()

        assertTrue(sync.status(1).first().reserveHistoryUnavailable)
        assertFalse(sync.status(2).first().reserveHistoryUnavailable)
        coVerify { store.save("owner", 0L, page) }
        coVerify { queue.complete(usdt, BigInteger.ONE) }
        coVerify { store.finish("owner", true) }
        coVerify(exactly = 0) { store.save("reserve", any(), any(), any()) }
        coVerify(exactly = 0) { activation.resume() }
        coVerify(exactly = 0) { rpcHistory.startSync(any()) }

        val reserve = HistoryPage("reserve", emptyList(), false)
        coEvery { api.page(match { it.after == 17L && it.reserve != null }) } returns reserve

        assertTrue(sync.requestBalanceRefresh(1))
        runCurrent()

        assertFalse(sync.status(1).first().reserveHistoryUnavailable)
        coVerify { store.save("reserve", 17L, reserve, balanceOwner = "owner") }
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
            store.save("owner", 0L, rotated)
        }
        observer.cancelAndJoin()
    }

    @Test
    fun nodeAndServerRecoverIndependently() = runTest {
        coEvery { api.page(any()) } throws IOException()

        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.finish("owner", false) }
        assertFalse(sync.status(1).first().balanceUnavailable)

        coEvery { api.page(any()) } returns page
        every { balances.getTrxBalance("first") } throws TronUnavailableException(IOException())

        sync.requestBalanceRefresh(1)
        runCurrent()

        coVerify { store.finish("owner", true) }
        assertTrue(sync.status(1).first().balanceUnavailable)
        assertFalse(sync.status(2).first().balanceUnavailable)

        every { balances.getTrxBalance("first") } returns BigInteger.ONE

        sync.requestBalanceRefresh(1)
        runCurrent()

        assertFalse(sync.status(1).first().balanceUnavailable)
    }

    @Test
    fun localAuthorizationFailureDoesNotStartRpcFallbackOrMoveTheCursor() = runTest {
        coEvery { api.page(any()) } throws WalletRequestAuthorizationRejected()
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.finish("owner", false) }
        coVerify(exactly = 0) { store.save(any(), any(), any(), any()) }
        coVerify(exactly = 0) { rpcHistory.startSync(any()) }
        assertFalse(sync.status(1).first().balanceUnavailable)
    }

    @Test
    fun localPersistenceFailureDoesNotStartRpcFallback() = runTest {
        coEvery { store.save("owner", 0L, page) } throws IOException()
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        coVerify { store.finish("owner", false) }
        coVerify(exactly = 0) { rpcHistory.startSync(any()) }
    }

    @Test
    fun rpcFallbackRunsOnceDuringAnOutageAndDoesNotAdvanceTheApiCursor() = runTest {
        coEvery { api.page(any()) } throws IOException()
        backgroundScope.launch { sync.observe(1) }
        runCurrent()

        advanceTimeBy(120_000L)
        runCurrent()

        coVerify(exactly = 1) { rpcHistory.startSync(1) }
        coVerify(exactly = 0) { store.save(any(), any(), any(), any()) }
        coVerify(exactly = 0) { activation.resume() }

        coEvery { api.page(any()) } returns page
        advanceTimeBy(60_000L)
        runCurrent()

        coVerify(exactly = 1) { store.save("owner", 0L, page) }
        coVerify(exactly = 1) { rpcHistory.startSync(1) }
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
        coVerify(exactly = 2) { store.finish("owner", true) }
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
        coVerify(exactly = 0) { store.finish(any(), any()) }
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
        coVerify(exactly = 0) { store.finish(any(), any()) }
    }
}
