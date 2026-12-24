package com.profpay.data.transfer.service

import android.content.Context
import androidx.room.withTransaction
import com.profpay.core.common.WalletSpace
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.common.ext.editAndCommit
import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.TransferAttempt
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Перенос незавершённых заявок из предыдущей версии приложения. Новые заявки живут только в Room. */
@Singleton
internal class TransferRequestStore @Inject constructor(
    @ApplicationContext context: Context,
    private val db: AppDatabase,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) {
    private val preferences = context.getSharedPreferences(
        WalletSpace.current.storageName("submitted_transfers"), Context.MODE_PRIVATE,
    )
    private val mutex = Mutex()

    suspend fun migrate(owner: String) = withContext(io) {
        mutex.withLock {
            val entries = preferences.all
            if (entries.isEmpty()) return@withLock

            val migrated = db.withTransaction {
                val userId = db.getProfileDao().getProfileUserId()
                val wallet = checkNotNull(db.getAddressDao().getAddressEntityByAddress(owner))
                val addresses = db.getWalletSyncDao().addresses(wallet.walletId).toSet()
                val attempts = db.getTransferAttemptDao()

                entries.mapNotNull { (key, value) ->
                    val attempt = readLegacyAttempt(key, value, userId, owner, addresses) ?: return@mapNotNull null

                    if (attempts.claim(attempt) == -1L) {
                        val existing = attempts.find(owner, attempt.sender, attempt.recipient, attempt.token, attempt.amount)
                        check(existing?.requestId == attempt.requestId && existing.txId == attempt.txId)
                    }
                    key
                }
            }

            // После сбоя между commit Room и очисткой повторный импорт сверит обе записи.
            if (migrated.isNotEmpty()) {
                check(preferences.editAndCommit { migrated.forEach { remove(it) } })
            }
        }
    }

    private fun readLegacyAttempt(
        key: String,
        value: Any?,
        userId: Long,
        owner: String,
        addresses: Set<String>,
    ): TransferAttempt? {
        val parts = key.split(':')
        if (parts.size != 5 || parts[0].toLongOrNull() != userId) return null

        val (_, sender, recipient, token, amount) = parts
        if (sender !in addresses || token !in setOf("TRX", "USDT")) return null

        val fields = (value as String).split('|')
        check(fields.size == 4 && fields[0].isNotBlank() && fields[1].isNotBlank())
        return TransferAttempt(
            fields[0], owner, sender, recipient, token, amount, fields[1], fields[2].toLong(),
        )
    }
}
