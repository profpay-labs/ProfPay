package com.profpay.wallet.recovery

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransactionStatusCode
import com.profpay.core.database.entities.wallet.TransactionType
import com.profpay.core.security.KeystoreCryptoManager
import com.profpay.core.tron.impl.AddressUtilitiesImpl
import com.profpay.data.user.repository.local.ProfileRepositoryImpl
import com.profpay.data.wallet.operation.ReplaceSotOperation
import com.profpay.data.wallet.repository.WalletCreationRepositoryImpl
import com.profpay.data.wallet.repository.local.AddressLocalRepositoryImpl
import com.profpay.data.wallet.repository.local.WalletProfileLocalRepositoryImpl
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.UpdateDerivedIndexParams
import com.profpay.domain.wallet.model.UpdateDerivedIndexResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.model.WalletDataResult
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.usecase.ReplaceSot
import java.math.BigInteger
import java.net.SocketTimeoutException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito

class SotReplacementStorageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val addresses = AddressLocalRepositoryImpl(db.getAddressDao())
    private val profiles = ProfileRepositoryImpl(db.getProfileDao())
    private val crypto = KeystoreCryptoManager()
    private val tron = AddressUtilitiesImpl()
    private val history = Mockito.mock(WalletHistorySync::class.java)
    private val remote = TestWalletApi()
    private val storage = WalletCreationRepositoryImpl(profiles, crypto, db, tron, remote, Dispatchers.IO)
    private var walletAlias: String? = null

    @After
    fun close() {
        db.close()
        walletAlias?.let(crypto::deleteKey)
    }

    @Test
    fun interruptedLocalWriteRecoversArchiveHistoryAndActivationFromServerIndices() = runBlocking {
        val wallet = createWallet()
        val interruptedStorage = object : WalletCreationRepository by storage {
            override suspend fun synchronizeCells(walletId: Long, owner: String, indices: List<Int>) {
                if (indices[1] == 7) throw CancellationException("Test interruption before Room commit")
                storage.synchronizeCells(walletId, owner, indices)
            }
        }

        val interrupted = runCatching { operation(wallet, interruptedStorage)(wallet.old) }

        assertTrue(interrupted.exceptionOrNull() is CancellationException)
        assertEquals(7, remote.indices[1])
        assertEquals(2, addresses.getByAddress(wallet.old.address)?.sotIndex?.toInt())
        assertTrue(db.getAddressActivationDao().queued(RESERVE).isEmpty())

        // Синхронизация после запуска применяет тот же снимок индексов, который отдаёт сервер.
        repeat(2) { storage.synchronizeCells(wallet.old.walletId, wallet.root, remote.indices) }

        assertArchivedWithHistory(wallet, activeIndex = 7)
        assertEquals(1, remote.requests.size)
    }

    @Test
    fun timeoutAfterServerCommitReadsTheResultAndQueuesOnlyOneActivation() = runBlocking {
        val wallet = createWallet()
        remote.respond = { Result.failure(SocketTimeoutException("Test lost response after commit")) }
        val replace = operation(wallet)

        assertEquals(ReplaceSot.Outcome.Replaced, replace(wallet.old))
        assertEquals(ReplaceSot.Outcome.ChangedElsewhere, replace(wallet.old))

        assertArchivedWithHistory(wallet, activeIndex = 7)
        assertEquals(1, remote.requests.size)
    }

    @Test
    fun competingReplacementAppliesTheWinningSnapshotWithoutActivatingArchivedCells() = runBlocking {
        val wallet = createWallet()
        remote.respond = {
            remote.indices = listOf(1, 8, 3, 4, 5, 6)
            Result.failure(IllegalStateException("Test stale cell rejected by Wallet API"))
        }

        val outcome = operation(wallet)(wallet.old)

        assertEquals(ReplaceSot.Outcome.ChangedElsewhere, outcome)
        assertArchivedWithHistory(wallet, activeIndex = 8)
        val intermediate = db.getAddressDao().getWalletAddresses(wallet.old.walletId).single { it.sotDerivationIndex == 7 }
        assertEquals(-1, intermediate.sotIndex.toInt())
        assertEquals(1, remote.requests.size)
    }

    private fun operation(wallet: WalletCase, creation: WalletCreationRepository = storage): ReplaceSot {
        val selection = Mockito.mock(ActiveWalletManager::class.java)
        Mockito.`when`(selection.activeWalletId).thenReturn(wallet.old.walletId)

        return ReplaceSotOperation(
            addresses, profiles, WalletProfileLocalRepositoryImpl(db.getWalletProfileDao()),
            selection, remote, creation, history, crypto, tron, Dispatchers.IO,
        )
    }

    private suspend fun createWallet(): WalletCase {
        val source = tron.generateAddressAndMnemonic().addressesWithKeysForM
        val root = source.addresses.first().address
        walletAlias = root
        val data = WalletAddressesData(
            source.entropy,
            source.addresses.map {
                WalletAddressesData.AddressData(it.address, it.publicKey, it.indexSot, it.indexDerivationSot)
            },
        )

        val id = try {
            storage.insertNewCryptoAddresses(
                data,
                UserProfile(
                    userId = 10,
                    appId = UUID.randomUUID().toString(),
                    deviceToken = UUID.randomUUID().toString(),
                    isActive = false,
                ),
            )
        } finally {
            source.entropy.fill(0)
        }

        val old = checkNotNull(addresses.getByAddress(source.addresses[2].address))
        val transaction = TransactionEntity(
            txId = UUID.randomUUID().toString(),
            receiverAddressId = old.id,
            receiverAddress = old.address,
            senderAddressId = null,
            senderAddress = "fixture",
            walletId = id,
            tokenName = "TRX",
            amount = BigInteger.TEN,
            timestamp = 1,
            status = "SUCCESS",
            type = TransactionType.RECEIVE.index,
            statusCode = TransactionStatusCode.SUCCESS.index,
        )
        db.getTransactionsDao().insertIfMissing(transaction)
        val tokenId = db.getTokenDao().getTokenIdByAddressIdAndTokenName(old.id, "TRX")
        db.getTokenDao().updateTronBalanceViaId(BigInteger.TEN, old.id, "TRX")
        db.getCentralAddressDao().insertNewCentralAddress(
            CentralAddressEntity(0, RESERVE, "fixture-public", "fixture", BigInteger.valueOf(10_000_000)),
        )

        return WalletCase(root, old, transaction, tokenId)
    }

    private suspend fun assertArchivedWithHistory(wallet: WalletCase, activeIndex: Int) {
        val archived = checkNotNull(addresses.getByAddress(wallet.old.address))
        assertEquals(wallet.old.copy(sotIndex = -1), archived)
        val cipher = db.getWalletProfileDao().getWalletCipherData(archived.walletId)
        val entropy = crypto.decrypt(wallet.root, cipher.iv, cipher.cipherText)
        val key = try {
            tron.deriveKeyAtIndex(entropy, archived.sotDerivationIndex.toLong())
        } finally {
            entropy.fill(0)
        }

        assertEquals(archived.address, tron.publicKeyToAddress(key.publicKeyBytes))
        assertEquals(BigInteger.TEN, db.getTokenDao().balance(wallet.tokenId))
        val saved = db.getTransactionsDao().getTransactionByTxId(wallet.transaction.txId)
        assertEquals(wallet.transaction, saved.copy(transactionId = null))

        val replacement = db.getAddressDao().getWalletAddresses(wallet.old.walletId).single { it.sotIndex.toInt() == 2 }
        assertEquals(activeIndex, replacement.sotDerivationIndex)
        assertEquals(listOf(replacement.address), db.getAddressActivationDao().queued(RESERVE))
        assertEquals(BigInteger.valueOf(10_000_000), db.getCentralAddressDao().getCentralAddress()?.balance)
    }

    private data class WalletCase(
        val root: String,
        val old: WalletAddressLocal,
        val transaction: TransactionEntity,
        val tokenId: Long,
    )

    private class TestWalletApi : WalletRepository by Mockito.mock(WalletRepository::class.java) {
        var indices = (1..6).toList()
        val requests = mutableListOf<UpdateDerivedIndexParams>()
        var respond: () -> Result<UpdateDerivedIndexResult> = { Result.success(UpdateDerivedIndexResult("")) }

        override suspend fun getWalletData(address: String) = Result.success(WalletDataResult(10, indices, ""))

        override suspend fun updateDerivedIndex(params: UpdateDerivedIndexParams): Result<UpdateDerivedIndexResult> {
            requests.add(params)
            indices = indices.toMutableList().apply {
                set(params.newSotAddress.index - 1, params.newSotAddress.derivationIndex)
            }

            return respond()
        }
    }

    private companion object {
        const val RESERVE = "test-reserve"
    }
}
