package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.database.entities.wallet.ShownNotification
import com.profpay.core.database.entities.wallet.WalletSync
import java.math.BigInteger
import kotlinx.coroutines.flow.Flow

@Dao
interface WalletSyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(targets: List<BalanceRefresh>)

    @Query("SELECT * FROM balance_refresh WHERE owner = :owner ORDER BY id")
    suspend fun pending(owner: String): List<BalanceRefresh>

    @Query(
        """
        SELECT b.* FROM balance_refresh b
        WHERE EXISTS (
            SELECT 1 FROM addresses a
            JOIN wallet_profile w ON w.id = a.wallet_id
            WHERE a.address = b.address
        ) OR (b.token = 'TRX' AND b.address = (SELECT address FROM central_address ORDER BY central_id LIMIT 1))
        ORDER BY b.id LIMIT :limit
        """,
    )
    suspend fun pendingForBackground(limit: Int): List<BalanceRefresh>

    @Query("SELECT EXISTS(SELECT 1 FROM balance_refresh WHERE id = :id)")
    suspend fun isPending(id: Long): Boolean

    @Query(
        """
        SELECT b.* FROM balance_refresh b
        JOIN addresses a ON a.address = b.address
        WHERE b.owner = :owner AND (:reserve IS NULL OR b.address <> :reserve OR b.token <> 'TRX')
        ORDER BY b.id
        """,
    )
    suspend fun pendingWalletBalances(owner: String, reserve: String?): List<BalanceRefresh>

    @Query(
        """
        SELECT * FROM balance_refresh
        WHERE owner IN (:owner, :address) AND address = :address AND token = 'TRX'
        ORDER BY id
        """,
    )
    suspend fun pendingReserveBalance(owner: String, address: String): List<BalanceRefresh>

    @Query("""SELECT s.* FROM wallet_sync s JOIN addresses a ON a.address = s.owner
              WHERE a.wallet_id = :walletId AND a.is_general_address = 1 LIMIT 1""")
    fun observe(walletId: Long): Flow<WalletSync?>

    @Query("SELECT lastSuccessAt FROM wallet_sync WHERE owner = :owner")
    suspend fun lastSuccess(owner: String): Long?

    @Query("SELECT * FROM wallet_sync WHERE owner = :owner")
    suspend fun load(owner: String): WalletSync?

    @Upsert
    suspend fun save(sync: WalletSync)

    @Query("DELETE FROM balance_refresh WHERE id = :id AND owner = :owner")
    suspend fun remove(id: Long, owner: String): Int

    @Query("""UPDATE tokens SET balance = :amount WHERE token_name = :token
              AND address_id = (SELECT address_id FROM addresses WHERE address = :address)""")
    suspend fun updateToken(address: String, token: String, amount: BigInteger)

    @Query("UPDATE central_address SET balance = :amount WHERE address = :address")
    suspend fun updateCentral(address: String, amount: BigInteger)

    @Transaction
    suspend fun complete(target: BalanceRefresh, amount: BigInteger): Boolean {
        // Если пришло новое событие, старый RPC-ответ уже не имеет права менять баланс.
        require(amount.signum() >= 0)
        if (remove(target.id, target.owner) != 1) return false
        updateToken(target.address, target.token, amount)
        if (target.token == "TRX") updateCentral(target.address, amount)
        return true
    }

    @Query("""SELECT a.address FROM addresses a WHERE a.wallet_id = :walletId AND a.blockchain_name = 'Tron'""")
    suspend fun addresses(walletId: Long): List<String>

    // На старых установках может быть несколько строк. Берём тот же резерв, что и CentralAddressDao.
    @Query("SELECT address FROM central_address ORDER BY central_id LIMIT 1")
    suspend fun central(): String?

    @Query("SELECT address FROM central_address ORDER BY central_id LIMIT 1")
    fun observeCentral(): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun claim(notification: ShownNotification): Long

    @Query("SELECT EXISTS(SELECT 1 FROM shown_notifications WHERE eventId = :key)")
    suspend fun wasShown(key: String): Boolean

    @Query("SELECT * FROM shown_notifications WHERE eventId = :key")
    suspend fun shownNotification(key: String): ShownNotification?

    @Query("UPDATE shown_notifications SET pendingDeliveryId = NULL WHERE eventId = :key")
    suspend fun acknowledgeNotification(key: String)

    @Query("DELETE FROM shown_notifications WHERE eventId = :key")
    suspend fun release(key: String)
}
