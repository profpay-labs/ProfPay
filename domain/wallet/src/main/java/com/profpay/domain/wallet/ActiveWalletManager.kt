package com.profpay.domain.wallet

import kotlinx.coroutines.flow.StateFlow

/**
 * Менеджер активного кошелька.
 * Single Source of Truth для текущего выбранного walletId.
 *
 * Интерфейс в domain-слое, реализация в app/data.
 */
interface ActiveWalletManager {

    // У каждого выбора свой объект, даже при возврате к тому же кошельку.
    class Selection(val walletId: Long)

    val activeWalletSelection: StateFlow<Selection>

    /**
     * Flow текущего walletId для реактивных подписок.
     */
    val activeWalletIdFlow: StateFlow<Long>

    /**
     * Синхронный доступ к текущему walletId.
     * Использовать только когда Flow невозможен (например, в Interceptor).
     */
    val activeWalletId: Long

    /**
     * Устанавливает активный кошелёк.
     */
    suspend fun setActiveWallet(walletId: Long)

    /** Удаляет локальный профиль и при необходимости выбирает следующий кошелёк. */
    suspend fun deleteWallet(walletId: Long)

    /**
     * Проверяет, есть ли активный кошелёк.
     */
    fun hasActiveWallet(): Boolean

    suspend fun restoreSelection()

    companion object {
        /** Значение, означающее отсутствие кошелька */
        const val NO_WALLET_ID = -1L
    }
}
