package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Query
import com.profpay.core.database.entities.wallet.AutomaticAmlJob

@Dao
interface AutomaticAmlJobDao {
    @Query("SELECT * FROM automatic_aml_jobs WHERE walletId = :walletId ORDER BY createdAt, txId LIMIT :limit")
    suspend fun jobs(walletId: Long, limit: Int): List<AutomaticAmlJob>

    @Query(
        """
        SELECT * FROM automatic_aml_jobs
        WHERE walletId = :walletId AND retryAt <= :now
        ORDER BY retryAt, createdAt, txId LIMIT :limit
        """,
    )
    suspend fun ready(walletId: Long, now: Long, limit: Int): List<AutomaticAmlJob>

    @Query("SELECT EXISTS(SELECT 1 FROM automatic_aml_jobs WHERE walletId = :walletId)")
    suspend fun hasPending(walletId: Long): Boolean

    @Query("UPDATE automatic_aml_jobs SET retryAt = :retryAt WHERE txId = :txId AND address = :address AND token = :token")
    suspend fun defer(txId: String, address: String, token: String, retryAt: Long)

    @Query("DELETE FROM automatic_aml_jobs WHERE txId = :txId AND address = :address AND token = :token")
    suspend fun remove(txId: String, address: String, token: String)

    @Query("DELETE FROM automatic_aml_jobs WHERE submissionStarted = 0")
    suspend fun removeUnsubmitted()
}
