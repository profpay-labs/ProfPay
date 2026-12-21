package com.profpay.data.transfer.service

import android.os.SystemClock
import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.AddressActivationDao
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.api.TronTransactionsApi
import com.profpay.data.transfer.api.Activation
import com.profpay.data.transfer.api.ActivationResult
import com.profpay.data.transfer.api.ReserveApi
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import java.math.BigInteger
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test

class SotActivationTest {
    private val db = mockk<AppDatabase>()
    private val dao = mockk<AddressActivationDao>()
    private val auth = mockk<WalletAuthProvider>()
    private val central = mockk<CentralAddressLocalRepository>()
    private val profiles = mockk<ProfileLocalRepository>()
    private val factory = mockk<RetrofitFactory>()
    private val api = mockk<ReserveApi>()
    private val tron = mockk<Tron>()
    private val transactions = mockk<TronTransactionsApi>()

    @Before
    fun setUp() {
        mockkStatic(SystemClock::class, Log::class)
        every { SystemClock.elapsedRealtime() } returns 1L
        every { Log.w(any(), any<String>()) } returns 0

        val account = mockk<CentralAddressLocal>()
        every { account.address } returns "reserve"
        coEvery { central.get() } returns account
        every { auth.getWalletAddress() } returns "wallet"
        coEvery { profiles.getAppId() } returns "phone"
        coEvery { profiles.getDeviceToken() } returns "test"

        every { db.getAddressActivationDao() } returns dao
        coEvery { dao.find("reserve") } returns null
        coEvery { dao.queued("reserve") } returns listOf("cell")
        every { factory.createAuthenticatedApi(ReserveApi::class.java) } returns api
        every { tron.transactions } returns transactions
    }

    @After
    fun tearDown() {
        unmockkStatic(SystemClock::class, Log::class)
    }

    @Test
    fun pendingPaymentOnAnotherDevicePreventsSigning() = runTest {
        val pending = Activation("other", 120_000L)
        coEvery { api.activation(any()) } returns ActivationResult(false, pending)
        every { transactions.activationCanBeReleased("other", 120_000L) } returns false

        val activation = SotActivation(
            db, auth, mockk(), central, tron, profiles, factory, StandardTestDispatcher(testScheduler),
        )
        activation.resume()

        verify(exactly = 1) { transactions.activationCanBeReleased("other", 120_000L) }
        verify(exactly = 0) { transactions.getSignedTrxTransaction(any(), any(), any(), any()) }
        verify(exactly = 0) { transactions.broadcastSignedTrx(any()) }
        coVerify(exactly = 0) { dao.finishRequest(any(), any()) }
    }

    @Test
    fun otherDevicesConfirmedActivationIsNeverPaidAgainEvenIfTheNodeInitiallyLags() = runTest {
        val pending = Activation("other", 120_000L)
        coEvery { api.activation(any()) } returns ActivationResult(false, pending)
        every { transactions.activationCanBeReleased(pending.txId, pending.expiresAt) } returns true
        val chain = mockk<TronAddressApi>()
        every { tron.addressUtilities } returns chain
        every { chain.getTrxBalance("reserve") } returns BigInteger.valueOf(10_000_000)
        coEvery { chain.isAddressActivatedOnSolidChain("cell", pending.expiresAt) } returnsMany listOf(null, true)
        val addresses = mockk<AddressLocalRepository>()
        coEvery { addresses.getByAddress("cell") } returns WalletAddressLocal(2, 1, "Tron", "cell", "public", false, 1, 7)
        coEvery { dao.finishRequest("reserve", "cell") } returns Unit
        val dispatcher = StandardTestDispatcher(testScheduler)

        SotActivation(db, auth, addresses, central, tron, profiles, factory, dispatcher).resume()

        coVerify(exactly = 0) { dao.finishRequest(any(), any()) }
        verify(exactly = 0) { transactions.broadcastSignedTrx(any()) }

        SotActivation(db, auth, addresses, central, tron, profiles, factory, dispatcher).resume()

        coVerify(exactly = 1) { dao.finishRequest("reserve", "cell") }
        coVerify(exactly = 0) { api.activation(match { it.next != null }) }
        verify(exactly = 0) { transactions.getSignedTrxTransaction(any(), any(), any(), any()) }
        verify(exactly = 0) { transactions.broadcastSignedTrx(any()) }
    }

    @Test
    fun unavailableCoordinationLeavesRequestQueuedWithoutBroadcast() = runTest {
        coEvery { api.activation(any()) } throws IOException()

        val activation = SotActivation(
            db, auth, mockk(), central, tron, profiles, factory, StandardTestDispatcher(testScheduler),
        )
        activation.resume()

        coVerify(exactly = 1) { api.activation(match { it.next == null && it.reserve.address == "reserve" }) }
        coVerify(exactly = 0) { dao.finishRequest(any(), any()) }
        verify(exactly = 0) { transactions.broadcastSignedTrx(any()) }
    }
}
