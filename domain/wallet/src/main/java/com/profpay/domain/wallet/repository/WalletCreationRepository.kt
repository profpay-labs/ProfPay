package com.profpay.domain.wallet.repository

import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData

interface WalletEnrollment {
    suspend fun enroll(data: WalletAddressesData, importing: Boolean, owner: Long?): UserProfile

    suspend fun recover(data: WalletAddressesData, owner: Long?, recoveryCode: String): UserProfile

    suspend fun merge(data: WalletAddressesData, mergeToken: String, recoveryCode: String?): UserProfile

    fun completeMerge(attemptId: String)
}

/**
 * Репозиторий для создания кошельков.
 * Чистый интерфейс без Android-зависимостей.
 */
interface WalletCreationRepository {
    /**
     * Возвращает главный адрес кошелька (derivation index = 0).
     */
    fun getWalletAlias(addressesData: WalletAddressesData): String?

    /**
     * Сохраняет адреса кошелька в локальное хранилище.
     * @return ID созданного кошелька
     */
    suspend fun insertNewCryptoAddresses(addressesData: WalletAddressesData, profile: UserProfile? = null): Long

    suspend fun restoreDeletedWallet(recovery: RecoveryResult.Success.Local)

    suspend fun repairIncompleteWallet(walletId: Long)

    suspend fun synchronizeCells(walletId: Long, owner: String, indices: List<Int>)
}
