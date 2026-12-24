package com.profpay.data.transfer.service

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.network.di.NetworkModule
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.Tron
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.core.tron.api.TronAccountsApi
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.api.TronEstimateApi
import com.profpay.core.tron.api.TronHttpApi
import com.profpay.core.tron.api.TronSmartContractApi
import com.profpay.core.tron.api.TronStakingApi
import com.profpay.core.tron.api.TronTransactionsApi
import com.profpay.core.tron.model.SignedTransactionData
import com.profpay.data.transfer.api.Activation
import com.profpay.data.transfer.api.ActivationRequest
import com.profpay.data.transfer.api.ActivationResult
import com.profpay.domain.security.repository.PinManager
import com.profpay.domain.transfer.usecase.ActivateSots
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import java.io.IOException
import java.math.BigInteger
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito

class SotActivationRoomTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "sot-activation-${UUID.randomUUID()}"
    private lateinit var db: AppDatabase

    private val auth = Mockito.mock(WalletAuthProvider::class.java)
    private val lock = AppLockManager(Mockito.mock(PinManager::class.java))
    private val wallets = Mockito.mock(ActiveWalletManager::class.java)
    private val selected = MutableStateFlow(ActiveWalletManager.Selection(1L))
    private val reserve = Mockito.mock(CentralAddressLocalRepository::class.java)
    private val profiles = Mockito.mock(ProfileLocalRepository::class.java)
    private val addressApi = Mockito.mock(TronAddressApi::class.java)
    private val transactions = Mockito.mock(TronTransactionsApi::class.java)
    private val immediateActivation = Mockito.mock(ActivateSots::class.java)
    private val signed = SignedTransactionData("a".repeat(64), signedTxn = null, expiresAtMillis = 120_000L)
    private val sends = AtomicInteger()
    private val serverReservation = AtomicReference<Activation?>()
    private val beforeAcquire = AtomicReference<() -> Unit>({})
    private val onAcquired = AtomicReference<() -> Unit>({})
    private val json = NetworkModule.provideJson()
    private val tron = Tron(
        addressApi,
        Mockito.mock(TronAccountsApi::class.java),
        transactions,
        Mockito.mock(TronStakingApi::class.java),
        Mockito.mock(TronSmartContractApi::class.java),
        Mockito.mock(TronEstimateApi::class.java),
        Mockito.mock(TronHttpApi::class.java),
    )
    private val reserveClient = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val body = Buffer()
        checkNotNull(request.body).writeTo(body)
        val command = json.decodeFromString<ActivationRequest>(body.readUtf8())
        assertEquals(RESERVE, command.reserve.address)

        val authorization = checkNotNull(request.tag(WalletRequestAuthorization::class.java))
        assertEquals("root", authorization.address)

        val next = command.next
        if (next != null) beforeAcquire.get().invoke()
        if (!authorization.isCurrent()) throw WalletRequestAuthorizationRejected()

        val previous = serverReservation.get()
        val reply = if (next == null) {
            ActivationResult(acquired = false, pending = previous)
        } else {
            assertEquals(previous?.txId, command.previousTxId)
            val acquired = serverReservation.compareAndSet(previous, next)
            if (acquired) onAcquired.get().invoke()

            ActivationResult(acquired = acquired)
        }

        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(json.encodeToString(reply).toResponseBody("application/json".toMediaType()))
            .build()
    }.build()
    private val factory = RetrofitFactory(
        NetworkModule.provideConverterFactory(json), reserveClient, reserveClient, "https://activation.test/",
    )

    @Before
    fun setUp(): Unit = runBlocking {
        reopen()
        lock.unlock()
        db.getWalletProfileDao().insert(WalletProfileEntity(1, "Wallet", byteArrayOf(), byteArrayOf()))
        db.getAddressDao().insert(AddressEntity(null, 1, "Tron", "root", "public-root", true, 0, 0))
        db.getAddressDao().insert(AddressEntity(null, 1, "Tron", CELL, "public-cell", false, 1, 1))
        db.getAddressDao().insert(AddressEntity(null, 1, "Tron", "archived", "public-archived", false, -1, 2))
        db.getAddressDao().insert(AddressEntity(null, 2, "Tron", "removed", "public-removed", false, 1, 1))
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity(RESERVE, "public-reserve", ""))

        Mockito.`when`(auth.getWalletAddress()).thenReturn("root")
        Mockito.`when`(wallets.activeWalletSelection).thenReturn(selected)
        Mockito.`when`(profiles.getAppId()).thenReturn("test-app")
        Mockito.`when`(profiles.getDeviceToken()).thenReturn("test-device")
        Mockito.`when`(reserve.get()).thenReturn(
            CentralAddressLocal(address = RESERVE, publicKey = "public-reserve", privateKey = ""),
        )
        Mockito.`when`(addressApi.getTrxBalance(RESERVE)).thenReturn(BigInteger.valueOf(10_000_000))
        Mockito.`when`(addressApi.getCreateNewAccountFeeInSystemContract()).thenReturn(BigInteger.valueOf(1_000_000))
        Mockito.`when`(transactions.getSignedTrxTransaction(RESERVE, CELL, byteArrayOf(), BigInteger.valueOf(1_000)))
            .thenReturn(signed)
        Mockito.`when`(addressApi.isAddressActivatedOnSolidChain(CELL, 0)).thenReturn(false)
        Mockito.`when`(addressApi.isAddressActivated(CELL)).thenReturn(false)
        Mockito.`when`(
            transactions.broadcastSignedTrx(
                Mockito.eq(signed) ?: signed,
                Mockito.any<() -> Boolean>() ?: { false },
            ),
        ).thenAnswer { invocation ->
            check(invocation.getArgument<() -> Boolean>(1).invoke())
            sends.incrementAndGet()
            throw IOException("Broadcast response lost")
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(databaseName)
        reserveClient.dispatcher.executorService.shutdown()
        reserveClient.connectionPool.evictAll()
    }

    @Test
    fun reopensTheQueueAndReconcilesAProcessedBroadcastWithoutPayingAgain(): Unit = runBlocking {
        val result = recordDeposit()
        assertTrue(result is IncomingTransactionProcessor.CentralAddressResult.Deposited)
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
        val historyId = db.getTransactionsDao().events(DEPOSIT, 0).single().transactionId

        reopen()
        newActivation().resume()

        assertEquals(1, sends.get())
        assertEquals(signed.txid, db.getAddressActivationDao().find(RESERVE)?.txId)
        assertEquals(Activation(signed.txid, signed.expiresAtMillis), serverReservation.get())

        reopen()
        newActivation().resume()

        assertEquals(1, sends.get())
        assertEquals(signed.txid, db.getAddressActivationDao().find(RESERVE)?.txId)

        Mockito.`when`(transactions.activationCanBeReleased(signed.txid, signed.expiresAtMillis)).thenReturn(true)
        Mockito.`when`(addressApi.isAddressActivatedOnSolidChain(CELL, signed.expiresAtMillis)).thenReturn(null)
        reopen()
        newActivation().resume()

        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
        assertEquals(signed.txid, db.getAddressActivationDao().find(RESERVE)?.txId)
        assertEquals(1, sends.get())

        Mockito.`when`(addressApi.isAddressActivatedOnSolidChain(CELL, signed.expiresAtMillis)).thenReturn(true)
        reopen()
        newActivation().resume()
        assertEquals(IncomingTransactionProcessor.CentralAddressResult.Skipped, recordDeposit())

        assertTrue(db.getAddressActivationDao().queued(RESERVE).isEmpty())
        assertNull(db.getAddressActivationDao().find(RESERVE))
        assertEquals(historyId, db.getTransactionsDao().events(DEPOSIT, 0).single().transactionId)
        assertEquals(1, sends.get())
        Mockito.verify(transactions).getSignedTrxTransaction(RESERVE, CELL, byteArrayOf(), BigInteger.valueOf(1_000))
    }

    @Test
    fun replacingThePinSessionDuringServerReservationPreventsBroadcast() = runBlocking {
        recordDeposit()
        val previousSession = lock.unlockedSession.value
        onAcquired.set {
            lock.lock()
            lock.unlock()
        }

        newActivation().resume()

        assertTrue(previousSession !== lock.unlockedSession.value)
        assertEquals(Activation(signed.txid, signed.expiresAtMillis), serverReservation.get())
        assertEquals(signed.txid, db.getAddressActivationDao().find(RESERVE)?.txId)
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
        assertEquals("Activation from a previous PIN session", 0, sends.get())
    }

    @Test
    fun replacingThePinSessionBeforeSigningKeepsTheQueueAndDoesNotOpenTheKey() = runBlocking {
        recordDeposit()
        Mockito.`when`(addressApi.getCreateNewAccountFeeInSystemContract()).thenAnswer {
            lock.lock()
            lock.unlock()
            BigInteger.valueOf(1_000_000)
        }

        newActivation().resume()

        Mockito.verifyNoInteractions(reserve, transactions)
        assertNull(db.getAddressActivationDao().find(RESERVE))
        assertNull(serverReservation.get())
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
    }

    @Test
    fun switchingAwayAndBackWhileSigningPreventsReservation() = runBlocking {
        recordDeposit()
        Mockito.`when`(transactions.getSignedTrxTransaction(RESERVE, CELL, byteArrayOf(), BigInteger.valueOf(1_000)))
            .thenAnswer {
                selected.value = ActiveWalletManager.Selection(2L)
                selected.value = ActiveWalletManager.Selection(1L)
                signed
            }

        newActivation().resume()

        assertNull(db.getAddressActivationDao().find(RESERVE))
        assertNull(serverReservation.get())
        assertEquals(0, sends.get())
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
    }

    @Test
    fun rejectedBeforeServerRequestReleasesOnlyTheUnsentReservation() = runBlocking {
        recordDeposit()
        beforeAcquire.set { lock.lock() }

        newActivation().resume()

        assertNull(db.getAddressActivationDao().find(RESERVE))
        assertNull(serverReservation.get())
        assertEquals(0, sends.get())
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
    }

    @Test
    fun lostServerReservationResponseKeepsTheSignedAttemptAfterRestart(): Unit = runBlocking {
        recordDeposit()
        onAcquired.set { throw IOException("Reservation response lost") }

        newActivation().resume()

        assertEquals(Activation(signed.txid, signed.expiresAtMillis), serverReservation.get())
        assertEquals(signed.txid, db.getAddressActivationDao().find(RESERVE)?.txId)
        assertEquals(0, sends.get())

        reopen()
        newActivation().resume()

        assertEquals(signed.txid, db.getAddressActivationDao().find(RESERVE)?.txId)
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
        assertEquals(0, sends.get())
        Mockito.verify(transactions).activationCanBeReleased(signed.txid, signed.expiresAtMillis)
        Mockito.verify(transactions).getSignedTrxTransaction(RESERVE, CELL, byteArrayOf(), BigInteger.valueOf(1_000))
    }

    @Test
    fun activationInsertFailureRollsBackTheDepositAndBalanceRequest() = runBlocking {
        db.openHelper.writableDatabase.execSQL(
            """
            CREATE TRIGGER reject_activation_task BEFORE INSERT ON address_activation_requests
            BEGIN
                SELECT RAISE(ABORT, 'test activation insert failure');
            END
            """.trimIndent(),
        )

        val error = runCatching { recordDeposit() }.exceptionOrNull()

        assertTrue(error is SQLiteConstraintException)
        assertTrue(db.getTransactionsDao().events(DEPOSIT, 0).isEmpty())
        assertTrue(db.getWalletSyncDao().pending(RESERVE).isEmpty())
        Mockito.verifyNoInteractions(immediateActivation)

        db.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_activation_task")
        assertTrue(recordDeposit() is IncomingTransactionProcessor.CentralAddressResult.Deposited)
        assertEquals(listOf(CELL), db.getAddressActivationDao().queued(RESERVE))
        assertEquals(1, db.getTransactionsDao().events(DEPOSIT, 0).size)
    }

    @Test
    fun depositWithoutPaymentPermissionOnlyPlansABalanceRefresh() = runBlocking {
        assertTrue(recordDeposit(allowActivation = false) is IncomingTransactionProcessor.CentralAddressResult.Deposited)

        assertTrue(db.getAddressActivationDao().queued(RESERVE).isEmpty())
        assertEquals(1, db.getWalletSyncDao().pending(RESERVE).size)
        Mockito.verifyNoInteractions(immediateActivation)
    }

    private fun reopen() {
        if (::db.isInitialized) db.close()
        db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()
    }

    private fun newActivation(): SotActivation {
        val receipts = object : TransferReceiptVerifier {
            override suspend fun verify(claim: TransferClaim): TransferVerification {
                assertEquals(TransferClaim(DEPOSIT, "trx", "sender", RESERVE, "TRX", 10_000_000.toBigInteger(), 1L), claim)
                return TransferVerification.Confirmed(claim.eventKey)
            }

            override suspend fun confirmedTrxBalance(address: String): BigInteger {
                assertEquals(RESERVE, address)
                return 10_000_000.toBigInteger()
            }
        }

        val funding = VerifyReserveFunding(db, receipts)
        return SotActivation(db, auth, lock, wallets, reserve, tron, profiles, funding, factory, Dispatchers.IO)
    }

    private suspend fun recordDeposit(allowActivation: Boolean = true) =
        IncomingTransactionProcessor(ConfirmedTransferStore(db), immediateActivation)
            .processCentralAddressTransaction(
                DEPOSIT, "sender", RESERVE, "10000000", "TRX", 1, "trx", activateAddresses = allowActivation,
            )

    private companion object {
        const val RESERVE = "reserve"
        const val CELL = "cell"
        const val DEPOSIT = "deposit"
    }
}
