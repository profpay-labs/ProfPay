package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Query
import com.profpay.core.database.entities.wallet.AutomaticAmlJob

@Dao
interface AutomaticAmlJobDao {
    @Query("SELECT * FROM automatic_aml_jobs WHERE walletId = :walletId ORDER BY createdAt, txId LIMIT :limit")
    suspend fun jobs(walletId: Long, limit: Int): List<AutomaticAmlJob>

    @Query("DELETE FROM automatic_aml_jobs WHERE txId = :txId")
    suspend fun remove(txId: String)

    @Query("DELETE FROM automatic_aml_jobs WHERE submissionStarted = 0")
    suspend fun removeUnsubmitted()
}
