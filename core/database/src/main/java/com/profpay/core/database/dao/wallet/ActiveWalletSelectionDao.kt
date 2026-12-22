package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.profpay.core.database.entities.wallet.ActiveWalletSelection

@Dao
interface ActiveWalletSelectionDao {
    @Query("SELECT * FROM active_wallet WHERE id = 0")
    suspend fun current(): ActiveWalletSelection?

    @Upsert
    suspend fun save(selection: ActiveWalletSelection)
}
