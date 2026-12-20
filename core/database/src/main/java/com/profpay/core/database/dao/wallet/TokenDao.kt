package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.profpay.core.database.entities.wallet.TokenEntity
import java.math.BigInteger

@Dao
interface TokenDao {
    @Query("SELECT token_name FROM tokens WHERE address_id = :addressId")
    suspend fun names(addressId: Long): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tokens: List<TokenEntity>)

    @Insert(entity = TokenEntity::class)
    suspend fun insert(tokenEntity: TokenEntity): Long

    @Query("UPDATE tokens SET balance = :amount WHERE address_id = :addressId AND token_name = :tokenName")
    suspend fun updateTronBalanceViaId(
        amount: BigInteger,
        addressId: Long,
        tokenName: String,
    )

    @Query("SELECT balance FROM tokens WHERE token_id = :tokenId")
    suspend fun balance(tokenId: Long): BigInteger?

    @Query("SELECT amount FROM pending_transaction WHERE token_id = :tokenId")
    suspend fun reservedAmounts(tokenId: Long): List<BigInteger>

    @Query("SELECT token_id FROM tokens WHERE address_id = :addressId AND token_name = :tokenName")
    suspend fun findTokenId(addressId: Long, tokenName: String): Long?

    @Query("SELECT token_id FROM tokens WHERE address_id = :addressId AND token_name = :tokenName")
    suspend fun getTokenIdByAddressIdAndTokenName(
        addressId: Long,
        tokenName: String,
    ): Long
}
