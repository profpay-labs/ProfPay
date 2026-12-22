package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.profpay.core.database.entities.wallet.IncomingPush

@Dao
interface IncomingPushDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(push: IncomingPush): Long

    @Query("SELECT * FROM incoming_push WHERE retryAt <= :now ORDER BY retryAt, id LIMIT :limit")
    suspend fun ready(now: Long, limit: Int): List<IncomingPush>

    @Query("SELECT EXISTS(SELECT 1 FROM incoming_push)")
    suspend fun hasPending(): Boolean

    @Query("UPDATE incoming_push SET verifiedKey = :key WHERE id = :id")
    suspend fun confirm(id: Long, key: String)

    @Query("UPDATE incoming_push SET retryAt = :nextAttemptAt WHERE id = :id")
    suspend fun defer(id: Long, nextAttemptAt: Long)

    @Query("DELETE FROM incoming_push WHERE id = :id")
    suspend fun remove(id: Long)
}
