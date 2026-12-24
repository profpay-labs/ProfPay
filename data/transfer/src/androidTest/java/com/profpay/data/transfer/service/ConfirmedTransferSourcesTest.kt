package com.profpay.data.transfer.service

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.PendingTransactionEntity
import com.profpay.core.database.entities.wallet.TokenEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransactionStatusCode
import com.profpay.core.database.entities.wallet.TransactionType
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAccountsApi
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.api.TronEstimateApi
import com.profpay.core.tron.api.TronHttpApi
import com.profpay.core.tron.api.TronSmartContractApi
import com.profpay.core.tron.api.TronStakingApi
import com.profpay.core.tron.api.TronTransactionsApi
import com.profpay.core.tron.model.Trc20TokenInfo
import com.profpay.core.tron.model.Trc20TransactionData
import com.profpay.core.tron.model.TronTransaction
import com.profpay.core.tron.model.TrxContract
import com.profpay.core.tron.model.TrxContractParameter
import com.profpay.core.tron.model.TrxContractValue
import com.profpay.core.tron.model.TrxRawData
import com.profpay.core.tron.model.TrxTransactionData
import com.profpay.core.tron.model.TrxTransactionRet
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.api.ConfirmedTransfer
import com.profpay.data.transfer.api.HistoryPage
import com.profpay.domain.transfer.usecase.ActivateSots
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import java.io.IOException
import java.math.BigInteger
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito

@OptIn(ExperimentalCoroutinesApi::class)
class ConfirmedTransferSourcesTest {
    private enum class Source { Push, WalletApi, Tron }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val addresses = Mockito.mock(AddressLocalRepository::class.java)
    private val activation = Mockito.mock(ActivateSots::class.java)
    private val node = Mockito.mock(TronAddressApi::class.java)
    private val http = HistoryResponses()
    private val tron = Tron(
        node,
        Mockito.mock(TronAccountsApi::class.java),
        Mockito.mock(TronTransactionsApi::class.java),
        Mockito.mock(TronStakingApi::class.java),
        Mockito.mock(TronSmartContractApi::class.java),
        Mockito.mock(TronEstimateApi::class.java),
        http,
    )

    private lateinit var db: AppDatabase
    private lateinit var history: HistoryStore
    private lateinit var push: IncomingTransactionProcessor
    private lateinit var fallback: TransactionSyncService

    @Before
    fun openDatabase() {
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        connectServices()
    }

    private fun connectServices() {
        val transfers = ConfirmedTransferStore(db)
        history = HistoryStore(db, transfers)
        push = IncomingTransactionProcessor(transfers, activation)
        fallback = TransactionSyncService(addresses, transfers, tron)
    }

    @After
    fun closeDatabase() = db.close()

    @Test
    fun everyOrderAndReplayKeepsTheFirstIdAndQueuesAmlOnlyOnce() = runTest {
        seedWallet()
        val orders = listOf(
            listOf(Source.Push, Source.WalletApi, Source.Tron),
            listOf(Source.Push, Source.Tron, Source.WalletApi),
            listOf(Source.WalletApi, Source.Push, Source.Tron),
            listOf(Source.WalletApi, Source.Tron, Source.Push),
            listOf(Source.Tron, Source.Push, Source.WalletApi),
            listOf(Source.Tron, Source.WalletApi, Source.Push),
        )

        for ((index, order) in orders.withIndex()) {
            val event = event(index + 1)
            var firstId: Long? = null
            var receivedPush = false

            for (source in order + order.reversed()) {
                when (source) {
                    Source.Push -> {
                        push(event)
                        receivedPush = true
                    }
                    Source.WalletApi -> savePage(event)
                    Source.Tron -> fallbackUsdt(event)
                }

                val row = db.getTransactionsDao().events(event.txId, WALLET_ID).single()
                if (firstId == null) firstId = row.transactionId

                assertNotNull(firstId)
                assertEquals("$order, $source", firstId, row.transactionId)
                val jobs = db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).filter { it.txId == event.txId }
                assertEquals("$order, $source", if (receivedPush) 1 else 0, jobs.size)
            }

            val row = db.getTransactionsDao().events(event.txId, WALLET_ID).single()
            assertEquals(event.eventKey, row.eventKey)
            assertEquals("Success", row.status)
        }
    }

    @Test
    fun verifiedHistoryRecoversMissedPushAndLatePushDoesNotBillAgain() = runTest {
        seedWallet()
        val timestamp = System.currentTimeMillis() - 1_000
        val deposit = event(1).copy(timestamp = timestamp, externalDeposit = true)
        fallbackUsdt(deposit)
        val before = db.getTransactionsDao().events(deposit.txId, WALLET_ID).single()

        assertTrue(recoverFromHistory(timestamp - 1_000, deposit))
        val queue = db.getAutomaticAmlJobDao()
        val job = queue.jobs(WALLET_ID, 10).single()
        assertTrue(job.fromHistory)
        assertEquals(timestamp, job.createdAt)
        assertEquals(before.transactionId, db.getTransactionsDao().events(deposit.txId, WALLET_ID).single().transactionId)

        queue.remove(job.txId, job.address, job.token)
        assertFalse(recoverFromHistory(timestamp - 1_000, deposit))
        assertTrue(push(deposit) is IncomingTransactionProcessor.ProcessResult.Received)
        assertTrue(queue.jobs(WALLET_ID, 10).isEmpty())
    }

    @Test
    fun historyRecoveryRespectsTheEnableTimeAndSkipsInternalTransfers() = runTest {
        seedWallet()
        val now = System.currentTimeMillis()
        val floor = now - 60_000
        val own = addWallet(8, "another-wallet")
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public-reserve", ""))
        val old = event(1).copy(timestamp = floor - 1)
        val outgoing = event(2).copy(timestamp = floor + 1, sender = RECIPIENT, recipient = "external")
        val ownTransfer = event(3).copy(timestamp = floor + 1, sender = own.address)
        val reserveTransfer = event(4).copy(timestamp = floor + 1, sender = "reserve", token = "TRX", amount = "6000000")
        val small = event(5).copy(timestamp = floor + 1, amount = "1000000")
        val disabledAtArrival = event(6).copy(timestamp = floor + 1)
        val transfers = listOf(old, outgoing, ownTransfer, reserveTransfer, small, disabledAtArrival)
        val unverified = event(7).copy(timestamp = floor + 1)
        push(disabledAtArrival, enabled = false)

        val page = transfers.map { it.copy(externalDeposit = true) } + unverified
        assertFalse(recoverFromHistory(floor, *page.toTypedArray()))
        assertTrue(db.getAutomaticAmlJobDao().jobs(WALLET_ID, 10).isEmpty())
    }

    @Test
    fun concurrentSourcesCommitOneOperationAndOneAmlJob() = runTest {
        seedWallet()
        val event = event(1).copy(timestamp = System.currentTimeMillis() - 1_000, externalDeposit = true)

        coroutineScope {
            listOf(
                async { push(event) },
                async { fallbackUsdt(event) },
                async { recoverFromHistory(event.timestamp - 1_000, event) },
            ).awaitAll()
        }

        val row = db.getTransactionsDao().events(event.txId, WALLET_ID).single()
        assertEquals(event.eventKey, row.eventKey)
        assertEquals(1, db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).size)
    }

    @Test
    fun unindexedObservationsKeepDistinctAmountsAndPromoteIdsToExactLogs() = runTest {
        seedWallet()
        val first = event(1)
        val second = first.copy(eventKey = "log:2", amount = "3000000")
        fallbackUsdt(second, first, second)

        val before = db.getTransactionsDao().events(first.txId, WALLET_ID)
            .associate { it.amount to it.transactionId }
        assertEquals(2, before.size)

        savePage(first, second, first.copy(eventKey = "log:3"))
        push(second)
        fallbackUsdt(first, second)

        val rows = db.getTransactionsDao().events(first.txId, WALLET_ID).associateBy { it.eventKey }
        assertEquals(setOf("log:0", "log:2", "log:3"), rows.keys)
        assertEquals(before[first.amount.toBigInteger()], rows.getValue("log:0").transactionId)
        assertEquals(before[second.amount.toBigInteger()], rows.getValue("log:2").transactionId)
        assertEquals(1, db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).size)
    }

    @Test
    fun reserveAndWalletHistoryBothKeepTheirIdsOnTronConfirmation() = runTest {
        seedWallet()
        db.getAddressDao().insert(AddressEntity(null, WALLET_ID, "Tron", "cell", "public-cell", false, 1, 1))
        val other = addWallet(8, "second-wallet")
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public-reserve", ""))

        val event = event(1).copy(
            token = "TRX", eventKey = "trx", sender = RECIPIENT, recipient = "reserve", amount = "6000000",
        )
        val dao = db.getTransactionsDao()
        dao.insertRow(legacyRow(event, walletId = WALLET_ID))
        dao.insertRow(legacyRow(event, walletId = other.walletId).copy(receiverAddress = other.address))
        val local = dao.events(event.txId, WALLET_ID).single()
        val unrelated = dao.events(event.txId, other.walletId).single()
        val attempt = TransferAttempt("request", RECIPIENT, RECIPIENT, "reserve", "TRX", event.amount, event.txId, 1000)
        db.getTransferAttemptDao().claim(attempt)
        val address = checkNotNull(db.getAddressDao().getAddressEntityByAddress(RECIPIENT))
        val tokenId = db.getTokenDao().insert(
            TokenEntity(addressId = checkNotNull(address.addressId), tokenName = "TRX", balance = BigInteger.TEN),
        )
        db.getPendingTransactionDao().insert(
            PendingTransactionEntity(tokenId = tokenId, txid = event.txId, amount = event.amount.toBigInteger()),
        )

        val contract = TrxContract(
            TrxContractParameter(TrxContractValue(amount = 6_000_000L, ownerAddress = RECIPIENT, toAddress = "reserve")),
            "TransferContract",
        )
        val observed = TrxTransactionData(
            ret = listOf(TrxTransactionRet("SUCCESS")),
            txId = event.txId,
            blockTimestamp = event.timestamp,
            rawData = TrxRawData(listOf(contract)),
        )
        for (address in listOf(RECIPIENT, "reserve")) {
            Mockito.`when`(node.hexToBase58CheckAddress(address)).thenReturn(address)
            Mockito.`when`(node.getTrxBalance(address)).thenReturn(BigInteger.TEN)
            http.trx[address] = listOf(observed)
        }

        runFallback()
        val reserveId = dao.events(event.txId, 0).single().transactionId

        savePage(event)
        repeat(2) {
            push.processCentralAddressTransaction(
                event.txId, event.sender, event.recipient, event.amount, event.token,
                event.timestamp, event.eventKey, activateAddresses = true,
            )
        }

        assertEquals(unrelated, dao.events(event.txId, other.walletId).single())
        val confirmed = dao.events(event.txId, WALLET_ID).single()
        assertEquals(local.transactionId, confirmed.transactionId)
        assertEquals(local.isProcessed, confirmed.isProcessed)
        assertEquals(local.commission, confirmed.commission)
        assertEquals("ONLY_MAIN", confirmed.status)
        assertEquals(reserveId, dao.events(event.txId, 0).single().transactionId)
        assertTrue(db.getPendingTransactionDao().pendingTransactionIsExistsByTxId(event.txId))
        assertTrue(db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).isEmpty())
        assertEquals(listOf("cell"), db.getAddressActivationDao().queued("reserve"))
        Mockito.verify(activation).resume()
    }

    @Test
    fun historyReplayAndIneligiblePushesDoNotStartAutoAml() = runTest {
        seedWallet()
        val optOut = event(1)
        val exactThreshold = event(2).copy(amount = "1000000")
        val own = addWallet(8, "second-wallet")
        val betweenWallets = event(3).copy(sender = own.address)
        val syncOnly = event(4)

        savePage(optOut, exactThreshold, betweenWallets, syncOnly)
        push(optOut, enabled = false)
        push(optOut, enabled = true)
        push(exactThreshold)
        push(betweenWallets)
        fallbackUsdt(syncOnly)

        assertTrue(db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).isEmpty())
        assertEquals(1, db.getTransactionsDao().events(betweenWallets.txId, own.walletId).size)
        assertEquals(1, db.getTransactionsDao().events(betweenWallets.txId, WALLET_ID).size)
    }

    @Test
    fun invalidWalletApiPagePreservesHistoryAndCursorUntilCorrected() = runTest {
        seedWallet()
        val previous = event(1)
        savePage(previous)

        val rows = db.getTransactionsDao()
        val saved = rows.events(previous.txId, WALLET_ID).single()
        val after = history.position(RECIPIENT)
        assertEquals(1L, after)

        val valid = event(2).copy(id = after + 1)
        val invalid = event(3).copy(id = after + 2, amount = "0")
        val page = HistoryPage(RECIPIENT, listOf(valid, invalid), hasMore = false)
        val failure = runCatching { history.save(RECIPIENT, after, page) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertEquals(saved, rows.events(previous.txId, WALLET_ID).single())
        assertTrue(rows.events(valid.txId, WALLET_ID).isEmpty())
        assertTrue(rows.events(invalid.txId, WALLET_ID).isEmpty())
        assertEquals(after, history.position(RECIPIENT))

        val corrected = invalid.copy(amount = valid.amount)
        history.save(RECIPIENT, after, page.copy(transfers = listOf(valid, corrected)))

        assertEquals(saved, rows.events(previous.txId, WALLET_ID).single())
        assertEquals(1, rows.events(valid.txId, WALLET_ID).size)
        assertEquals(1, rows.events(corrected.txId, WALLET_ID).size)
        assertEquals(corrected.id, history.position(RECIPIENT))
    }

    @Test
    fun fallbackRetriesOnlyTheFailedSourceAndKeepsIdsWhenWalletApiRecovers() = runTest {
        seedWallet()
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public-reserve", ""))
        val first = event(1)
        val incoming = event(2)
        val reserveEvent = event(3).copy(token = "TRX", eventKey = "trx", recipient = "reserve")

        savePage(first)
        history.save("reserve", 0, HistoryPage("reserve", listOf(reserveEvent), hasMore = false))
        http.usdt[RECIPIENT] = listOf(trc20(incoming))
        http.failingUsdt.add(RECIPIENT)

        val session = fallback.forWallet(WALLET_ID, testScheduler.timeSource)
        val retry = session.refresh(walletUnavailable = true, reserveAddress = "reserve") { true }
        assertTrue(db.getTransactionsDao().events(incoming.txId, WALLET_ID).isEmpty())
        assertEquals(1L, history.position(RECIPIENT))
        assertEquals(1L, history.position("reserve"))

        http.failingUsdt.clear()
        advanceTimeBy(retry.inWholeMilliseconds)
        session.refresh(walletUnavailable = true, reserveAddress = "reserve") { true }

        assertEquals(listOf(RECIPIENT, RECIPIENT), http.usdtRequests)
        assertEquals(listOf(RECIPIENT, "reserve"), http.trxRequests)
        val rows = db.getTransactionsDao()
        val fallbackId = checkNotNull(rows.events(incoming.txId, WALLET_ID).single().transactionId)
        assertEquals(1L, history.position(RECIPIENT))
        assertEquals(1L, history.position("reserve"))

        savePage(incoming)
        runFallback()

        val reconciled = rows.events(incoming.txId, WALLET_ID).single()
        assertEquals(fallbackId, reconciled.transactionId)
        assertEquals(incoming.eventKey, reconciled.eventKey)
        assertEquals(2L, history.position(RECIPIENT))
        assertEquals(1L, history.position("reserve"))
    }

    @Test
    fun tronBalanceFailureSurvivesRestartAndWalletApiReplayWithTheSameHistoryIds(): Unit = runTest {
        val name = "tron-balance-${UUID.randomUUID()}"
        db.close()

        try {
            db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            connectServices()
            seedWallet()
            val events = listOf(event(1), event(2))
            val addressId = checkNotNull(db.getAddressDao().getAddressEntityByAddress(RECIPIENT)?.addressId)
            db.getTokenDao().insert(TokenEntity(addressId = addressId, tokenName = "USDT", balance = BigInteger.ONE))
            Mockito.`when`(node.getUsdtBalance(RECIPIENT)).thenAnswer {
                throw TronUnavailableException(IOException())
            }

            fallbackUsdt(*events.toTypedArray())
            Mockito.verify(node, Mockito.never()).getUsdtBalance(RECIPIENT)
            val ids = events.map { db.getTransactionsDao().events(it.txId, WALLET_ID).single().transactionId }
            val pending = db.getWalletSyncDao().pending(RECIPIENT).single()
            assertEquals(BalanceRefresh(RECIPIENT, RECIPIENT, "USDT", pending.id), pending)
            assertNull(db.getTransactionsDao().historyPosition(RECIPIENT))

            val failure = runCatching { BalanceRefreshSync(db, node, Dispatchers.IO).drain() }.exceptionOrNull()
            assertTrue(failure is TronUnavailableException)
            assertEquals(pending, db.getWalletSyncDao().pending(RECIPIENT).single())

            db.close()
            db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            connectServices()
            fallbackUsdt(*events.toTypedArray())
            assertEquals(pending, db.getWalletSyncDao().pending(RECIPIENT).single())

            Mockito.doReturn(BigInteger.TEN).`when`(node).getUsdtBalance(RECIPIENT)
            val recovered = BalanceRefreshSync(db, node, Dispatchers.IO)
            assertFalse(recovered.drain())
            assertTrue(db.getWalletSyncDao().pending(RECIPIENT).isEmpty())

            savePage(*events.toTypedArray())
            assertEquals(2L, db.getTransactionsDao().historyPosition(RECIPIENT))
            val updated = db.getWalletSyncDao().pending(RECIPIENT).single()
            assertEquals(pending.copy(id = updated.id), updated)
            assertFalse(recovered.drain())

            savePage(*events.toTypedArray())

            val rows = events.map { db.getTransactionsDao().events(it.txId, WALLET_ID).single() }
            assertEquals(ids, rows.map { it.transactionId })
            assertEquals(events.map { it.eventKey }, rows.map { it.eventKey })
            assertEquals(events.map { it.amount.toBigInteger() }, rows.map { it.amount })
            val tokens = checkNotNull(db.getAddressDao().findAddressWithTokens(addressId, "Tron")).tokens
            assertEquals(BigInteger.TEN, tokens.single().token.balance)
            assertTrue(db.getWalletSyncDao().pending(RECIPIENT).isEmpty())
            assertTrue(db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun reserveOnlyTronTransferUsesTheSharedReserveQueueAndPreservesHistoryOnApiReplay() = runTest {
        seedWallet()
        val reserve = "reserve"
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity(reserve, "public-reserve", ""))

        val event = event(1).copy(token = "TRX", eventKey = "trx", recipient = reserve, amount = "6000000")
        Mockito.`when`(node.hexToBase58CheckAddress(event.sender)).thenReturn(event.sender)
        Mockito.`when`(node.hexToBase58CheckAddress(reserve)).thenReturn(reserve)
        val value = TrxContractValue(amount = event.amount.toLong(), ownerAddress = event.sender, toAddress = reserve)
        val contract = TrxContract(TrxContractParameter(value), "TransferContract")
        http.trx[reserve] = listOf(
            TrxTransactionData(
                ret = listOf(TrxTransactionRet("SUCCESS")),
                txId = event.txId,
                blockTimestamp = event.timestamp,
                rawData = TrxRawData(listOf(contract)),
            ),
        )

        runFallback()
        Mockito.verify(node, Mockito.never()).getTrxBalance(reserve)

        val before = db.getTransactionsDao().events(event.txId, 0).single()
        val queue = db.getWalletSyncDao()
        val pending = queue.pendingReserveBalance(RECIPIENT, reserve).single()
        assertEquals(BalanceRefresh(reserve, reserve, "TRX", pending.id), pending)
        assertTrue(queue.pending(RECIPIENT).isEmpty())
        assertNull(db.getTransactionsDao().historyPosition(reserve))

        history.save(reserve, 0, HistoryPage(reserve, listOf(event), hasMore = false))
        assertEquals(pending, queue.pendingReserveBalance(RECIPIENT, reserve).single())
        assertEquals(event.id, db.getTransactionsDao().historyPosition(reserve))

        Mockito.`when`(node.getTrxBalance(reserve)).thenReturn(BigInteger.TEN)
        assertFalse(BalanceRefreshSync(db, node, Dispatchers.IO).drain())

        assertEquals(BigInteger.TEN, db.getCentralAddressDao().getCentralAddress()?.balance)
        assertEquals(before, db.getTransactionsDao().events(event.txId, 0).single())
        assertTrue(db.getTransactionsDao().events(event.txId, WALLET_ID).isEmpty())
        Mockito.verify(node).getTrxBalance(reserve)
        Mockito.verifyNoInteractions(activation)
    }

    @Test
    fun pushDoesNotWaitForRpcAndFailedBalanceIsRetriedAfterReopeningRoom(): Unit = runTest {
        val name = "push-balance-${UUID.randomUUID()}"
        db.close()

        try {
            db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            connectServices()
            seedWallet()
            val event = event(1)
            val addressId = checkNotNull(db.getAddressDao().getAddressEntityByAddress(RECIPIENT)?.addressId)
            db.getTokenDao().insert(TokenEntity(addressId = addressId, tokenName = "USDT", balance = BigInteger.ONE))
            Mockito.`when`(node.getUsdtBalance(RECIPIENT)).thenAnswer {
                throw TronUnavailableException(IOException())
            }

            val saved = push(event)
            assertTrue(saved is IncomingTransactionProcessor.ProcessResult.Received)
            Mockito.verify(node, Mockito.never()).getUsdtBalance(RECIPIENT)
            val before = db.getTransactionsDao().events(event.txId, WALLET_ID).single()
            val pending = db.getWalletSyncDao().pending(RECIPIENT).single()
            assertEquals("USDT", pending.token)

            val balanceSync = BalanceRefreshSync(db, node, Dispatchers.IO)
            val failure = runCatching { balanceSync.drain() }.exceptionOrNull()
            assertTrue(failure is TronUnavailableException)
            assertEquals(pending, db.getWalletSyncDao().pending(RECIPIENT).single())

            db.close()
            db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
            connectServices()
            assertEquals(IncomingTransactionProcessor.ProcessResult.Skipped, push(event))
            assertEquals(pending, db.getWalletSyncDao().pending(RECIPIENT).single())
            Mockito.doReturn(BigInteger.TEN).`when`(node).getUsdtBalance(RECIPIENT)

            assertFalse(BalanceRefreshSync(db, node, Dispatchers.IO).drain())

            val tokens = checkNotNull(db.getAddressDao().findAddressWithTokens(addressId, "Tron")).tokens
            assertEquals(BigInteger.TEN, tokens.single().token.balance)
            assertEquals(before, db.getTransactionsDao().events(event.txId, WALLET_ID).single())
            assertEquals(1, db.getAutomaticAmlJobDao().jobs(WALLET_ID, 100).size)
            assertTrue(db.getWalletSyncDao().pending(RECIPIENT).isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun pushQueuesEachLocalCellUnderItsOwnWalletAndKeepsTheNewestTaskOnReplay() = runTest {
        seedWallet()
        val other = addWallet(8, "second-wallet")
        db.getAddressDao().insert(
            AddressEntity(null, WALLET_ID, "Tron", "cell", "public-cell", false, 1, 1),
        )
        val event = event(1).copy(sender = other.address, recipient = "cell")
        push(event)

        val sync = db.getWalletSyncDao()
        val receiver = sync.pending(RECIPIENT).single()
        val sender = sync.pending(other.address).single()
        assertEquals(BalanceRefresh(RECIPIENT, "cell", "USDT", receiver.id), receiver)
        assertEquals(BalanceRefresh(other.address, other.address, "USDT", sender.id), sender)

        push(event)
        assertEquals(receiver, sync.pending(RECIPIENT).single())
        assertEquals(sender, sync.pending(other.address).single())

        push(event(2).copy(recipient = "cell"))
        assertTrue(receiver.id < sync.pending(RECIPIENT).single().id)
        assertFalse(sync.complete(receiver, BigInteger.ONE))
        assertEquals(sender, sync.pending(other.address).single())
    }

    @Test
    fun reservePushQueuesTheSharedBalanceWithoutReadingTheReserveKeyOrBalance() = runTest {
        seedWallet()
        db.getCentralAddressDao().insertNewCentralAddress(CentralAddressEntity("reserve", "public-reserve", ""))
        val event = event(1).copy(token = "TRX", eventKey = "trx", recipient = "reserve")

        val result = push.processCentralAddressTransaction(
            event.txId, event.sender, event.recipient, event.amount, event.token,
            event.timestamp, event.eventKey, activateAddresses = false,
        )

        assertTrue(result is IncomingTransactionProcessor.CentralAddressResult.Deposited)
        Mockito.verifyNoInteractions(activation)
        Mockito.verify(node, Mockito.never()).getTrxBalance("reserve")
        val pending = db.getWalletSyncDao().pendingReserveBalance(RECIPIENT, "reserve").single()
        assertEquals(BalanceRefresh("reserve", "reserve", "TRX", pending.id), pending)

        Mockito.`when`(node.getTrxBalance("reserve")).thenReturn(BigInteger.TEN)
        assertFalse(BalanceRefreshSync(db, node, Dispatchers.IO).drain())
        assertEquals(BigInteger.TEN, db.getCentralAddressDao().getCentralAddress()?.balance)
        assertEquals(1, db.getTransactionsDao().events(event.txId, 0).size)
    }

    private suspend fun seedWallet() {
        db.getProfileDao().insertNewProfile(ProfileEntity(userId = 19L))
        val address = addWallet(WALLET_ID, RECIPIENT)
        Mockito.`when`(addresses.getSotsWithTokensByBlockchain("Tron", WALLET_ID))
            .thenReturn(listOf(AddressWithTokensLocal(address, emptyList())))
    }

    private suspend fun addWallet(walletId: Long, address: String): WalletAddressLocal {
        db.getWalletProfileDao().insert(WalletProfileEntity(walletId, address, byteArrayOf(1), byteArrayOf(2)))
        val id = db.getAddressDao().insert(AddressEntity(null, walletId, "Tron", address, "public-$address", true, 0, 0))

        Mockito.`when`(node.getUsdtBalance(address)).thenReturn(BigInteger.TEN)
        Mockito.`when`(node.getTrxBalance(address)).thenReturn(BigInteger.TEN)

        return WalletAddressLocal(id, walletId, "Tron", address, "public-$address", true, 0, 0)
    }

    private suspend fun push(event: ConfirmedTransfer, enabled: Boolean = true) =
        push.processNewTransaction(
            event.txId, event.recipient, event.sender, event.recipient, event.amount, event.token,
            event.timestamp, enabled, event.eventKey,
        )

    private suspend fun recoverFromHistory(since: Long, vararg events: ConfirmedTransfer): Boolean {
        val after = history.position(RECIPIENT)
        val page = events.mapIndexed { index, event -> event.copy(id = after + index + 1L) }

        return history.save(RECIPIENT, after, HistoryPage(RECIPIENT, page, hasMore = false), WALLET_ID) { since }
    }

    private suspend fun savePage(vararg events: ConfirmedTransfer) {
        val after = history.position(RECIPIENT)
        val page = events.mapIndexed { index, event -> event.copy(id = after + index + 1L) }

        history.save(RECIPIENT, after, HistoryPage(RECIPIENT, page, hasMore = false))
    }

    private suspend fun fallbackUsdt(vararg events: ConfirmedTransfer) {
        http.usdt[RECIPIENT] = events.map(::trc20)

        runFallback()
    }

    private suspend fun runFallback() {
        val reserve = db.getWalletSyncDao().central()
        fallback.forWallet(WALLET_ID).refresh(walletUnavailable = true, reserveAddress = reserve) { true }
    }

    private fun trc20(event: ConfirmedTransfer) = Trc20TransactionData(
        event.txId, Trc20TokenInfo("USDT", USDT_CONTRACT_ADDRESS, 6), event.timestamp,
        event.sender, event.recipient, "Transfer", event.amount,
    )

    private fun legacyRow(event: ConfirmedTransfer, walletId: Long) = TransactionEntity(
        txId = event.txId,
        senderAddressId = null,
        receiverAddressId = null,
        senderAddress = event.sender,
        receiverAddress = event.recipient,
        walletId = walletId,
        tokenName = event.token,
        amount = event.amount.toBigInteger(),
        timestamp = 1L,
        status = "ONLY_MAIN",
        isProcessed = true,
        type = TransactionType.SEND.index,
        statusCode = TransactionStatusCode.PENDING.index,
    )

    private fun event(index: Int) = ConfirmedTransfer(
        id = 1L,
        txId = index.toString(16).padStart(64, '0'),
        eventKey = "log:0",
        blockHeight = 5L,
        timestamp = 1_700_000_000_000L,
        sender = "external-sender",
        recipient = RECIPIENT,
        token = "USDT",
        amount = "2000000",
    )

    private class HistoryResponses : TronHttpApi {
        val trx = mutableMapOf<String, List<TrxTransactionData>>()
        val usdt = mutableMapOf<String, List<Trc20TransactionData>>()
        val failingUsdt = mutableSetOf<String>()
        val trxRequests = mutableListOf<String>()
        val usdtRequests = mutableListOf<String>()

        override suspend fun getTrxTransactions(address: String, limit: Int): Result<List<TrxTransactionData>> {
            trxRequests.add(address)
            return Result.success(trx[address].orEmpty())
        }

        override suspend fun getTrc20Transactions(
            address: String,
            contractAddress: String?,
            limit: Int,
        ): Result<List<Trc20TransactionData>> {
            usdtRequests.add(address)
            if (address in failingUsdt) return Result.failure(IOException())

            return Result.success(usdt[address].orEmpty())
        }

        override suspend fun getAllTransactions(address: String, limit: Int): Result<List<TronTransaction>> =
            error("Unexpected history endpoint")
    }

    private companion object {
        const val WALLET_ID = 7L
        const val RECIPIENT = "recipient"
    }
}
