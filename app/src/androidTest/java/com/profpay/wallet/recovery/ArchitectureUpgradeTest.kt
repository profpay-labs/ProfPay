package com.profpay.wallet.recovery

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.profpay.core.crypto.WalletFile
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.core.database.entities.wallet.AddressEntity
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.core.database.entities.wallet.HistoryCursor
import com.profpay.core.database.entities.wallet.IncomingPush
import com.profpay.core.database.entities.wallet.TokenEntity
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.WalletProfileEntity
import com.profpay.data.backup.WalletArchive
import com.profpay.data.backup.WalletEntry
import com.profpay.wallet.workers.AutomaticAmlWorker
import com.profpay.wallet.workers.BalanceRefreshWorker
import com.profpay.wallet.workers.IncomingPushWorker
import com.profpay.wallet.workers.PendingTransactionCleanupWorker
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureUpgradeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixture = checkNotNull(InstrumentationRegistry.getArguments().getString("architectureFixture"))
    private val databaseName = "architecture-upgrade-$fixture"
    private val file = context.filesDir.resolve("$databaseName.ppwallet")
    private val preferences = context.getSharedPreferences(databaseName, Context.MODE_PRIVATE)

    @Test
    fun seedPreviousApk() = runBlocking {
        assertTrue(fixture.matches(Regex("[0-9a-f]{24}")))
        assertTrue(!file.exists())

        withDatabase { database ->
            database.getProfileDao().insertNewProfile(ProfileEntity(userId = OWNER))
            database.getWalletProfileDao().insert(WalletProfileEntity(WALLET, "Fixture", byteArrayOf(1), byteArrayOf(2)))
            val cellId = database.getAddressDao().insert(
                AddressEntity(null, WALLET, "Tron", ROOT, "fixture-root-public", true, 0, 0),
            )
            database.getTokenDao().insert(TokenEntity(addressId = cellId, tokenName = "TRX", balance = 5_000_000.toBigInteger()))
            assertTrue(preferences.edit().putLong("cellId", cellId).commit())
            database.getCentralAddressDao().insertNewCentralAddress(
                CentralAddressEntity(RESERVE, "fixture-reserve-public", ""),
            )
            database.getTransactionsDao().insertRow(
                TransactionEntity(
                    transactionId = TRANSFER_ID, txId = TX, senderAddressId = null, receiverAddressId = cellId,
                    senderAddress = "fixture-sender", receiverAddress = ROOT, walletId = WALLET, tokenName = "TRX",
                    amount = 5_000_000.toBigInteger(), timestamp = 42L, status = "Success", type = 0, statusCode = 1,
                    eventKey = "trx",
                ),
            )
            database.getTransactionsDao().saveHistoryPosition(HistoryCursor(ROOT, 252))
            database.getIncomingPushDao().enqueue(
                IncomingPush(
                    TX, "trx", "fixture-sender", ROOT, "TRX", "5000000", 42, WALLET,
                    appId = "fixture-installation", allowPayments = true, receivedAt = 42, retryAt = 42,
                    verifiedKey = "trx",
                ),
            )
        }

        val entry = WalletEntry(
            "Fixture", ROOT, ByteArray(16) { 1 }, listOf(1, 2, 3, 4, 5, 6), emptyList(),
        )
        WalletArchive(OWNER, listOf(entry), null).use { archive ->
            val bytes = WalletFile.derive(PASSWORD.toCharArray()).use(archive::seal)
            file.writeBytes(bytes)
        }

        val requests = listOf(
            AutomaticAmlWorker::class.java,
            IncomingPushWorker::class.java,
            BalanceRefreshWorker::class.java,
            PendingTransactionCleanupWorker::class.java,
        ).map { worker ->
            OneTimeWorkRequest.Builder(worker)
                .setInitialDelay(Duration.ofDays(1))
                .addTag(databaseName)
                .build()
        }
        WorkManager.getInstance(context).enqueue(requests).result.get(10, TimeUnit.SECONDS)
        assertTrue(preferences.edit().putStringSet("work", requests.map { it.id.toString() }.toSet()).commit())
    }

    @Test
    fun readsExistingRoomTasksAndBackupAfterUpdate() = runBlocking {
        withDatabase { database ->
            assertEquals(OWNER, database.getProfileDao().getProfile()?.userId)
            assertEquals("Fixture", database.getWalletProfileDao().getWalletNameById(WALLET))
            assertEquals(RESERVE, database.getWalletSyncDao().central())
            val root = database.getAddressDao().getGeneralAddressWithTokens(preferences.getLong("cellId", -1), "Tron")
            assertEquals(ROOT, root.addressEntity.address)
            assertEquals(5_000_000.toBigInteger(), root.tokens.single().token.balance)
            assertEquals(TRANSFER_ID, database.getTransactionsDao().events(TX, WALLET).single().transactionId)
            assertEquals(252L, database.getTransactionsDao().historyPosition(ROOT))
            assertEquals("trx", database.getIncomingPushDao().ready(43, 2).single().verifiedKey)
        }

        WalletArchive.open(file.readBytes(), PASSWORD.toCharArray()).use { archive ->
            assertEquals(OWNER, archive.owner)
            assertEquals(ROOT, archive.entries.single().address)
        }

        val workManager = WorkManager.getInstance(context)
        val pending = workManager.getWorkInfosByTag(databaseName).get(10, TimeUnit.SECONDS)
        val savedIds = preferences.getStringSet("work", emptySet()).orEmpty()
        assertEquals(4, pending.size)
        assertEquals(savedIds.map(UUID::fromString).toSet(), pending.map(WorkInfo::id).toSet())
        assertTrue(pending.all { it.state == WorkInfo.State.ENQUEUED })

        workManager.cancelAllWorkByTag(databaseName).result.get(10, TimeUnit.SECONDS)
        assertTrue(file.delete())
        assertTrue(context.deleteDatabase(databaseName))
        assertTrue(context.deleteSharedPreferences(databaseName))
    }

    private suspend fun withDatabase(block: suspend (AppDatabase) -> Unit) {
        val database = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()

        try {
            block(database)
        } finally {
            database.close()
        }
    }

    private companion object {
        const val OWNER = 711L
        const val WALLET = 171L
        const val TRANSFER_ID = 101L
        const val TX = "synthetic-upgrade-transfer"
        const val ROOT = "TTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTT"
        const val RESERVE = "TXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX"
        const val PASSWORD = "test-only architecture fixture"
    }
}
