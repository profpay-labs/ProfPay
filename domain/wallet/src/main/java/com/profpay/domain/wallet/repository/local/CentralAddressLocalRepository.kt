package com.profpay.domain.wallet.repository.local

import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import java.math.BigInteger
import kotlinx.coroutines.flow.Flow

/**
 * Локальный репозиторий центрального адреса.
 */
interface CentralAddressLocalRepository {

    suspend fun migrateLegacyKey()

    suspend fun exportBackup(walletId: Long): ByteArray

    suspend fun verifyBackup(walletId: Long, backup: ByteArray)

    suspend fun restoreBackup(walletId: Long, backup: ByteArray)

    suspend fun restoreFromWalletBackup(reserve: CentralAddressLocal)

    suspend fun create()

    /**
     * Вставить новый центральный адрес.
     * @return ID вставленной записи
     */
    suspend fun insert(centralAddress: CentralAddressLocal): Long

    /**
     * Получить центральный адрес.
     */
    suspend fun get(): CentralAddressLocal?

    /**
     * Данные для экрана и истории без приватного ключа.
     */
    fun observeSummary(): Flow<CentralAddressSummary?>

    /**
     * Обновить баланс TRX.
     */
    suspend fun updateTrxBalance(balance: BigInteger)

    /**
     * Изменить центральный адрес.
     */
    suspend fun change(
        address: String,
        publicKey: String,
        privateKey: String,
    )

    /**
     * Проверить, существует ли центральный адрес.
     */
    suspend fun exists(): Boolean
}
