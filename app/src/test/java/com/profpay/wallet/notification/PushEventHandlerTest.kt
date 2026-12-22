package com.profpay.wallet.notification

import android.content.Context
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.WalletProfileDao
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.wallet.security.EmergencyPrivacy
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PushEventHandlerTest {
    private val context = mockk<Context>()
    private val db = mockk<AppDatabase>()
    private val sync = mockk<WalletSyncDao>()
    private val profiles = mockk<WalletProfileDao>()
    private val queue = mockk<IncomingPushQueue>(relaxUnitFun = true)
    private val handler = PushEventHandler(db, mockk(), mockk(), mockk(), queue)

    @BeforeEach
    fun setUp() {
        mockkObject(EmergencyPrivacy, NotificationUtils)
        every { EmergencyPrivacy.active(context) } returns false
        every { db.getWalletSyncDao() } returns sync
        every { db.getWalletProfileDao() } returns profiles
        coEvery { sync.claim(any()) } returns 1L
        coEvery { profiles.hasAnyWalletProfile() } returns true
        every { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) } returns true
    }

    @AfterEach
    fun tearDown() {
        unmockkObject(NotificationUtils, EmergencyPrivacy)
    }

    @Test
    fun incomingPushIsOnlyEnqueuedByTheReceiver() = runBlocking {
        val event = PushEvent.NewTransaction(
            "a".repeat(64), "receiver", "sender", "receiver", "5000000",
            TransactionToken.USDT, RestTransactionType.DEFAULT, 1L, eventKey = "log:0",
        )

        handler.handle(context, event)

        coVerify(exactly = 1) { queue.enqueue(event) }
        coVerify(exactly = 0) { sync.claim(any()) }
        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun privateNotificationsAreSuppressedAfterRemoval() = runBlocking {
        every { EmergencyPrivacy.active(context) } returns true
        val sent = PushEvent.TransferSuccess("sent", "sender", 5000000L, "USDT")

        handler.handle(context, sent)
        coEvery { profiles.hasAnyWalletProfile() } returns false
        handler.handle(context, sent.copy(txid = "removed"))

        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "transfer-ok:sent") }
        verify(exactly = 0) { NotificationUtils.showNotification(context, any(), any(), any(), "transfer-ok:removed") }
    }
}
