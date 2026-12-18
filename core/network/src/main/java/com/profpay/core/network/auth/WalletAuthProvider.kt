package com.profpay.core.network.auth

interface WalletAuthProvider {
    fun getWalletAddress(): String?

    fun hasWallet(): Boolean

    suspend fun awaitWalletAddress(walletId: Long): String?

    /** Адрес, публичный ключ и подпись относятся к одному снимку выбранного кошелька. */
    fun signPayload(payload: String): SignedWalletRequest
}

class SignedWalletRequest(val address: String, val publicKey: String, val signature: String)
