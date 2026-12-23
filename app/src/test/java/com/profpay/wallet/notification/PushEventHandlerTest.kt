package com.profpay.wallet.notification

import android.content.Context
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.WalletSyncDao
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.notification.NotificationDelivery
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.data.transfer.service.IncomingPushQueue
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.operation.RecordContractDeployment
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.workers.IncomingPushScheduler
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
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
    private val profiles = mockk<WalletProfileLocalRepository>()
    private val contracts = mockk<SmartContractLocalRepository>()
    private val queue = mockk<IncomingPushQueue>(relaxUnitFun = true)
    private val scheduler = mockk<IncomingPushScheduler>(relaxUnitFun = true)
    private val handler = PushEventHandler(
        profiles, mockk(), RecordContractDeployment(contracts), queue, scheduler, NotificationDelivery(db),
    )

    @BeforeEach
    fun setUp() {
        mockkObject(EmergencyPrivacy, NotificationUtils)
        every { EmergencyPrivacy.active(context) } returns false
        every { db.getWalletSyncDao() } returns sync
        coEvery { sync.claim(any()) } returns 1L
        coEvery { sync.acknowledgeNotification(any()) } returns Unit
        coEvery { queue.enqueue(any()) } returns true
        coEvery { profiles.hasAny() } returns true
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

        coVerify(exactly = 1) { queue.enqueue(event.toIncomingTransferPush()) }
        verify(exactly = 1) { scheduler.request() }
        coVerify(exactly = 0) { sync.claim(any()) }
        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun pushDoesNotShowAnAmlReportAlreadyDeliveredByTheQueue() = runBlocking {
        val report = PushEvent.AmlPaymentSuccess("paid", "receiver", "USDT")
        val key = "aml-ok:paid:receiver:USDT"
        coEvery { sync.claim(match { it.eventId == key }) } returns -1L
        coEvery { sync.shownNotification(key) } returns ShownNotification(key)

        handler.handle(context, report)

        coVerify(exactly = 1) { sync.shownNotification(key) }
        verify(exactly = 0) { NotificationUtils.showNotification(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun deploymentRecordsTheFirstContractBeforePostingTheNotification() = runBlocking {
        val event = PushEvent.DeployContractSuccess("new-contract", "owner-address")
        val created = SmartContractLocal(contractAddress = event.contractAddress, ownerAddress = event.address)
        coEvery { contracts.get() } returns null
        coEvery { contracts.insert(created) } returns 1L

        handler.handle(context, event)

        coVerifyOrder {
            contracts.insert(created)
            sync.claim(match { it.eventId == "contract:new-contract" })
        }
        coVerify(exactly = 0) { contracts.restore(any()) }
    }

    @Test
    fun deploymentUpdatesAnExistingContractWithoutInsertingAnother() = runBlocking {
        val event = PushEvent.DeployContractSuccess("replacement-contract", "owner-address")
        coEvery { contracts.get() } returns SmartContractLocal(7L, "previous-contract", "owner-address", 2L, 3L)
        coEvery { contracts.restore(event.contractAddress) } returns Unit

        handler.handle(context, event)

        coVerifyOrder {
            contracts.restore(event.contractAddress)
            sync.claim(match { it.eventId == "contract:replacement-contract" })
        }
        coVerify(exactly = 0) { contracts.insert(any()) }
    }

    @Test
    fun privateNotificationsAreSuppressedAfterRemoval() = runBlocking {
        every { EmergencyPrivacy.active(context) } returns true
        val sent = PushEvent.TransferSuccess("sent", "sender", 5000000L, "USDT")

        handler.handle(context, sent)
        coEvery { profiles.hasAny() } returns false
        handler.handle(context, sent.copy(txid = "removed"))

        verify(exactly = 1) { NotificationUtils.showNotification(context, any(), any(), any(), "transfer-ok:sent", any()) }
        verify(exactly = 0) { NotificationUtils.showNotification(context, any(), any(), any(), "transfer-ok:removed", any()) }
    }
}
