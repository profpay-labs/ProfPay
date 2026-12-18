package com.profpay.domain.wallet.repository

import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveryResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Репозиторий для генерации и восстановления кошельков.
 */
interface WalletGenerationRepository {
    /**
     * Flow с результатом восстановления кошелька.
     */
    val recoveryResult: StateFlow<RecoveryResult>

    /**
     * Генерирует новый кошелёк с мнемоникой.
     */
    suspend fun generateNewWallet(): GeneratedWalletData

    /**
     * Восстанавливает кошелёк по мнемонике.
     */
    suspend fun recoverWalletFromMnemonic(mnemonic: String)

    /**
     * Очищает результат восстановления.
     */
    fun clearRecoveryResult()
}
