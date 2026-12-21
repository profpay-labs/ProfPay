package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.profpay.core.database.entities.wallet.CentralAddressEntity
import java.math.BigInteger
import kotlinx.coroutines.flow.Flow

@Dao
interface CentralAddressDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNewCentralAddress(addressEntity: CentralAddressEntity): Long

    @Query("SELECT * FROM central_address ORDER BY central_id LIMIT 1")
    suspend fun getCentralAddress(): CentralAddressEntity?

    @Query("SELECT * FROM central_address")
    suspend fun all(): List<CentralAddressEntity>

    @Query("UPDATE central_address SET private_key = :encrypted WHERE central_id = :id AND private_key = :original")
    suspend fun encryptIfUnchanged(id: Long, original: String, encrypted: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM central_address)")
    suspend fun isCentralAddressExists(): Boolean

    @Query(
        """UPDATE central_address SET balance = :value
           WHERE central_id = (SELECT central_id FROM central_address ORDER BY central_id LIMIT 1)""",
    )
    suspend fun updateTrxBalance(value: BigInteger)

    @Query("UPDATE central_address SET address = :address, public_key = :publicKey, private_key = :privateKey, balance = 0")
    suspend fun changeCentralAddress(
        address: String,
        publicKey: String,
        privateKey: String,
    )

    @Query(
        """
        SELECT address, balance,
               substr(private_key, 1, length(:encryptedPrefix)) = :encryptedPrefix AS encrypted,
               length(private_key) AS storedKeyLength
        FROM central_address
        ORDER BY central_id LIMIT 1
        """,
    )
    fun observeMetadata(encryptedPrefix: String): Flow<CentralAddressMetadata?>
}

data class CentralAddressMetadata(
    val address: String,
    val balance: BigInteger,
    val encrypted: Boolean,
    val storedKeyLength: Int,
)
