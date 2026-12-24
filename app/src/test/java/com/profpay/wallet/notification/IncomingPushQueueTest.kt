package com.profpay.wallet.notification

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.ProfileDao
import com.profpay.core.database.dao.TransactionsDao
import com.profpay.core.database.dao.wallet.AddressDao
import com.profpay.core.database.dao.wallet.IncomingPushDao
import com.profpay.core.database.dao.wallet.WalletProfileDao
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.IncomingPush
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferVerification
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.config.repository.AutoAmlPreferences
import com.profpay.data.config.repository.AutoAmlSettingsRepositoryImpl
import com.profpay.data.transfer.service.IncomingPushQueue
import com.profpay.data.transfer.service.IncomingTransactionProcessor
import com.profpay.domain.security.repository.WalletPrivacy
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.workers.AutomaticAmlScheduler
import com.profpay.wallet.workers.BalanceRefreshScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import java.io.IOException
import java.math.BigInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class IncomingPushQueueTest {
    private val context = mockk<Context>()
    private val preferences = mockk<SharedPreferences>()
    private val db = mockk<AppDatabase>()
    private val pushes = mockk<IncomingPushDao>()
    private val addresses = mockk<AddressDao>()
    private val wallets = mockk<WalletProfileDao>()
    private val profiles = mockk<ProfileDao>()
    private val transactions = mockk<TransactionsDao>()
    private val sync = mockk<WalletSyncDao>()
    private val verifier = mockk<TransferReceiptVerifier>()
    private val reserve = mockk<CentralAddressLocalRepository>()
    private val processor = mockk<IncomingTransactionProcessor>()
    private val autoAml = mockk<AutomaticAmlScheduler>(relaxUnitFun = true)
    private val balances = mockk<BalanceRefreshScheduler>(relaxUnitFun = true)

    private val stored = mutableMapOf<Long, IncomingPush>()
    private val shown = mutableMapOf<String, ShownNotification>()
    private val event = PushEvent.NewTransaction(
        "a".repeat(64), "T" + "r".repeat(33), "T" + "s".repeat(33), "T" + "r".repeat(33),
        "5000000", TransactionToken.USDT, RestTransactionType.DEFAULT, 1L,
    )

    private fun queue() = IncomingPushQueue(
        db, verifier, reserve, processor, WalletPrivacy { EmergencyPrivacy.active(context) },
        AutoAmlSettingsRepositoryImpl(preferences), NotificationDelivery(db),
        WalletQueueNotifications(context, autoAml, balances),
    )

    @BeforeEach
    fun setUp() {
        mockkObject(EmergencyPrivacy, NotificationUtils)
        mockkStatic(Log::class)
        every { Log.w(any(), any<String>()) } returns 0
        every { EmergencyPrivacy.active(context) } returns false
        every { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) } returns true

        every { db.getIncomingPushDao() } returns pushes
        every { db.getAddressDao() } returns addresses
        every { db.getWalletProfileDao() } returns wallets
        every { db.getProfileDao() } returns profiles
        every { db.getTransactionsDao() } returns transactions
        every { db.getWalletSyncDao() } returns sync
        every { preferences.registerOnSharedPreferenceChangeListener(any()) } returns Unit
        every { preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, true) } returns true
        coEvery { profiles.getSavedAppId() } returns "test-installation"
        coEvery { wallets.getWalletNameById(1L) } returns "Wallet"
        coEvery { addresses.getAddressEntityByAddress(event.to) } returns
            AddressEntity(1L, 1L, "Tron", event.to, "public", true, 0, 0)

        var nextId = 1L
        coEvery { pushes.enqueue(any()) } coAnswers {
            val item = firstArg<IncomingPush>()
            if (stored.values.any { it.txId == item.txId && it.eventKey == item.eventKey }) {
                -1L
            } else {
                val id = nextId++
                stored[id] = item.copy(id = id)
                id
            }
        }
        coEvery { pushes.ready(any(), any()) } coAnswers {
            stored.values.filter { it.retryAt <= firstArg<Long>() }.take(secondArg())
        }
        coEvery { pushes.hasPending() } answers { stored.isNotEmpty() }
        coEvery { pushes.confirm(any(), any()) } coAnswers {
            val id = firstArg<Long>()
            stored[id] = stored.getValue(id).copy(verifiedKey = secondArg())
        }
        coEvery { pushes.defer(any(), any()) } coAnswers {
            val id = firstArg<Long>()
            stored[id] = stored.getValue(id).copy(retryAt = secondArg())
        }
        coEvery { pushes.remove(any()) } coAnswers { stored.remove(firstArg()); Unit }

        coEvery { sync.claim(any()) } coAnswers {
            val notice = firstArg<ShownNotification>()
            if (shown.putIfAbsent(notice.eventId, notice) == null) 1L else -1L
        }
        coEvery { sync.shownNotification(any()) } answers { shown[firstArg()] }
        coEvery { sync.acknowledgeNotification(any()) } coAnswers {
            val key = firstArg<String>()
            shown[key] = shown.getValue(key).copy(pendingDeliveryId = null)
        }
        coEvery { processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any()) } returns
            IncomingTransactionProcessor.ProcessResult.Skipped
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(EmergencyPrivacy, NotificationUtils)
        unmockkStatic(Log::class)
    }

    @Test
    fun rpcFailureAndMissingReceiptKeepPushUntilARecreatedQueueCanConfirm() = runBlocking {
        val first = queue()
        val key = "log:2"
        first.enqueue(event.copy(eventKey = key).toIncomingTransferPush())

        assertEquals(key, stored.values.single().eventKey)
        coVerify(exactly = 0) { verifier.verify(any()) }

        coEvery { verifier.verify(any()) } throws TronUnavailableException(IOException())
        assertTrue(first.drain())

        coEvery { verifier.verify(any()) } returns TransferVerification.AwaitingReceipt
        assertTrue(first.drain())
        assertTrue(stored.values.single().retryAt > stored.values.single().receivedAt)
        assertNoEffects()

        val pending = stored.values.single()
        stored[pending.id] = pending.copy(retryAt = 0)
        coEvery { verifier.verify(match { it.eventKey == key }) } returns TransferVerification.Confirmed(key)
        coEvery { transactions.events(event.txid, 1L) } returns listOf(historyRow(key))

        assertFalse(queue().drain())

        coVerifyOrder {
            pushes.confirm(pending.id, "tls:$key")
            processor.processNewTransaction(event.txid, event.to, event.from, event.to, event.amount,
                "USDT", event.blockTimestamp, true, key)
            transactions.events(event.txid, 1L)
            sync.claim(match { it.transfer?.walletId == 1L })
            sync.acknowledgeNotification("${event.txid}:$key")
        }
        verify(exactly = 1) { autoAml.request() }
        verify(exactly = 1) {
            NotificationUtils.showNotification(context, "Получено 5 USDT", any(), NoticeKind.Income, "${event.txid}:$key", any())
        }
    }

    @Test
    fun legacyReceiptCannotStartPaidWorkWhileTrustedSourceIsUnavailable() = runBlocking {
        val first = queue()
        val key = "log:2"
        first.enqueue(event.copy(eventKey = key).toIncomingTransferPush())
        val pending = stored.values.single()
        stored[pending.id] = pending.copy(verifiedKey = key)
        coEvery { transactions.events(event.txid, 1L) } returns listOf(historyRow(key))
        coEvery { verifier.verify(any()) } throws TronUnavailableException(IOException())

        assertTrue(queue().drain())

        assertEquals(pending.id, stored.values.single().id)
        coVerify(exactly = 1) { verifier.verify(any()) }
        assertNoEffects()
    }

    @Test
    fun concurrentWorkersAndRedeliveriesNotifyEachCanonicalEventOnce() = runBlocking {
        val queue = queue()
        val keys = listOf("log:0", "log:2")
        coEvery { verifier.verify(any()) } answers {
            val claimed = firstArg<com.profpay.core.tron.impl.TransferClaim>().eventKey
            TransferVerification.Confirmed(if (claimed == "legacy") keys.first() else claimed)
        }
        coEvery { transactions.events(event.txid, 1L) } returns keys.map { historyRow(it) }

        queue.enqueue(event.toIncomingTransferPush())
        queue.enqueue(event.toIncomingTransferPush())
        keys.forEach { queue.enqueue(event.copy(eventKey = it).toIncomingTransferPush()) }
        assertEquals(3, stored.size)

        List(2) { async { queue.drain() } }.awaitAll()
        queue.enqueue(event.copy(eventKey = keys.first()).toIncomingTransferPush())
        assertFalse(queue.drain())

        for (key in keys) {
            verify(exactly = 1) {
                NotificationUtils.showNotification(context, any(), any(), any(), "${event.txid}:$key", any())
            }
        }
    }

    @Test
    fun resumesPendingNotificationWithSameTagAndWithoutAnotherRpc() = runBlocking {
        val queue = queue()
        val key = "log:0"
        val noticeKey = "${event.txid}:$key"
        coEvery { verifier.verify(any()) } returns TransferVerification.Confirmed(key)
        coEvery { transactions.events(event.txid, 1L) } returns listOf(historyRow(key))
        every { NotificationUtils.showNotification(context, any(), any(), any(), noticeKey, any()) } throws
            CancellationExceptionForTest()

        queue.enqueue(event.toIncomingTransferPush())
        val stopped = runCatching { queue.drain() }
        assertTrue(stopped.exceptionOrNull() is CancellationExceptionForTest)
        val tag = checkNotNull(shown.getValue(noticeKey).pendingDeliveryId)

        every { NotificationUtils.showNotification(context, any(), any(), any(), noticeKey, tag) } returns true
        assertFalse(queue().drain())

        coVerify(exactly = 1) { verifier.verify(any()) }
        verify(exactly = 2) { NotificationUtils.showNotification(context, any(), any(), any(), noticeKey, tag) }
        assertNull(shown.getValue(noticeKey).pendingDeliveryId)
    }

    @Test
    fun rejectedPushAndRemovedWalletHaveNoEffects() = runBlocking {
        val queue = queue()
        coEvery { verifier.verify(any()) } returns TransferVerification.Rejected
        queue.enqueue(event.toIncomingTransferPush())
        assertFalse(queue.drain())
        assertNoEffects()

        queue.enqueue(event.toIncomingTransferPush())
        coEvery { wallets.getWalletNameById(1L) } returns null
        assertFalse(queue.drain())

        coVerify(exactly = 1) { verifier.verify(any()) }
        assertNoEffects()
    }

    @Test
    fun privacyAndOptOutAreRespectedAcrossTheWait() = runBlocking {
        val queue = queue()
        val key = "log:0"
        coEvery { verifier.verify(any()) } returns TransferVerification.Confirmed(key)
        coEvery { transactions.events(any(), 1L) } returns listOf(historyRow(key))

        every { EmergencyPrivacy.active(context) } returns true
        queue.enqueue(event.toIncomingTransferPush())
        every { EmergencyPrivacy.active(context) } returns false
        assertFalse(queue.drain())

        val second = event.copy(txid = "b".repeat(64))
        queue.enqueue(second.toIncomingTransferPush())
        every { preferences.getBoolean(AutoAmlPreferences.ENABLED_KEY, true) } returns false
        assertFalse(queue.drain())

        coVerify(exactly = 2) {
            processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), false, key)
        }
        verify(exactly = 0) { autoAml.request() }
    }

    @Test
    fun carriesConfirmedKeyToSystemTrxAndDoesNotActivatePrivately() = runBlocking {
        val queue = queue()
        every { reserve.observeSummary() } returns flowOf(CentralAddressSummary(event.to, BigInteger.ZERO, true))
        every { EmergencyPrivacy.active(context) } returns true
        coEvery { wallets.hasAnyWalletProfile() } returns true
        coEvery { verifier.verify(any()) } returns TransferVerification.Confirmed("trx")
        coEvery { transactions.events(event.txid, 0L) } returns listOf(historyRow("trx"))
        coEvery { processor.processCentralAddressTransaction(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            IncomingTransactionProcessor.CentralAddressResult.Skipped

        val reservePush = event.copy(type = RestTransactionType.CENTRAL, token = TransactionToken.TRX, eventKey = "trx")
        queue.enqueue(reservePush.toIncomingTransferPush())
        assertFalse(queue.drain())

        coVerify(exactly = 1) {
            processor.processCentralAddressTransaction(event.txid, event.from, event.to, event.amount,
                "TRX", event.blockTimestamp, "trx", false)
        }
        verify(exactly = 1) {
            NotificationUtils.showNotification(context, any(), any(), NoticeKind.Income, "${event.txid}:trx", any())
        }
    }

    private fun assertNoEffects() {
        coVerify(exactly = 0) { processor.processNewTransaction(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
        verify(exactly = 0) { autoAml.request() }
        verify(exactly = 0) { balances.request() }
        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) }
    }

    private fun historyRow(key: String) = mockk<TransactionEntity> {
        every { eventKey } returns key
        every { receiverAddress } returns event.to
        every { statusCode } returns 1
    }

    private class CancellationExceptionForTest : kotlinx.coroutines.CancellationException()
}
