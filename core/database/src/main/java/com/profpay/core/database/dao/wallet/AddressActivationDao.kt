package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.profpay.core.database.entities.wallet.AddressActivation
import com.profpay.core.database.entities.wallet.AddressActivationRequest

@Dao
interface AddressActivationDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun enqueue(requests: List<AddressActivationRequest>)

    @Query(
        """
        INSERT OR IGNORE INTO address_activation_requests (payer, recipient)
        SELECT :payer, a.address FROM addresses a
        JOIN wallet_profile w ON w.id = a.wallet_id
        WHERE a.blockchain_name = 'Tron' AND a.sot_index > 0
        """,
    )
    suspend fun enqueueWalletCells(payer: String)

    @Query(
        """
        SELECT EXISTS (
            SELECT 1 FROM addresses a JOIN wallet_profile w ON w.id = a.wallet_id
            WHERE a.address = :recipient AND a.blockchain_name = 'Tron' AND a.sot_index > 0
        )
        """,
    )
    suspend fun isWalletCell(recipient: String): Boolean

    @Query("SELECT recipient FROM address_activation_requests WHERE payer = :payer ORDER BY recipient")
    suspend fun queued(payer: String): List<String>

    @Query("DELETE FROM address_activation_requests WHERE payer = :payer AND recipient = :recipient")
    suspend fun finishRequest(payer: String, recipient: String)

    @Query("SELECT * FROM address_activations WHERE payer = :payer")
    suspend fun find(payer: String): AddressActivation?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun claim(activation: AddressActivation): Long

    @Query("DELETE FROM address_activations WHERE payer = :payer AND txId = :txId")
    suspend fun remove(payer: String, txId: String)
}
