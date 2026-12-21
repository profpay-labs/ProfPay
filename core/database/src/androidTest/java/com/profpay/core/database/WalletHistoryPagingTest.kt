package com.profpay.core.database

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransactionStatusCode
import com.profpay.core.database.entities.wallet.TransactionType
import com.profpay.core.database.models.TransactionModel
import java.math.BigInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WalletHistoryPagingTest {
    @Test
    fun pagesKeepSameTimestampTransfersInOrderAndExcludeOtherWallets() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()

        try {
            val dao = db.getTransactionsDao()
            db.withTransaction {
                for (id in 1L..2_005L) {
                    dao.insertRow(transfer(id, walletId = 7))
                }
                dao.insertRow(transfer(2_006, walletId = 8))
                dao.insertRow(transfer(2_007, walletId = 0))
            }

            val source = dao.pageTransactions(7)
            val first = source.load(PagingSource.LoadParams.Refresh(null, 40, false)).page()
            val second = source.load(
                PagingSource.LoadParams.Append(checkNotNull(first.nextKey), 40, false),
            ).page()
            val last = source.load(PagingSource.LoadParams.Append(2_000, 40, false)).page()

            assertEquals((2_005L downTo 1_926L).toList(), (first.data + second.data).map { it.transactionId })
            assertEquals((5L downTo 1L).toList(), last.data.map { it.transactionId })
            assertNull(last.nextKey)
            assertEquals(listOf(2_005L, 2_004L, 2_003L), dao.observeRecentTransactions(7).first().map { it.transactionId })

            val invalidated = CompletableDeferred<Unit>()
            source.registerInvalidatedCallback { invalidated.complete(Unit) }
            dao.insertRow(transfer(2_008, walletId = 7))
            withTimeout(5_000) { invalidated.await() }

            val updated = dao.pageTransactions(7)
                .load(PagingSource.LoadParams.Refresh(null, 40, false))
                .page()
            assertEquals(2_008L, updated.data.first().transactionId)
        } finally {
            db.close()
        }
    }

    private fun PagingSource.LoadResult<Int, TransactionModel>.page() =
        this as PagingSource.LoadResult.Page<Int, TransactionModel>

    private fun transfer(id: Long, walletId: Long) = TransactionEntity(
        transactionId = id,
        txId = "fixture-$id",
        walletId = walletId,
        senderAddressId = null,
        receiverAddressId = null,
        senderAddress = "sender",
        receiverAddress = "receiver",
        tokenName = "USDT",
        amount = BigInteger.ONE,
        timestamp = 1_700_000_000_000L,
        status = "Success",
        type = TransactionType.RECEIVE.index,
        statusCode = TransactionStatusCode.SUCCESS.index,
    )
}
