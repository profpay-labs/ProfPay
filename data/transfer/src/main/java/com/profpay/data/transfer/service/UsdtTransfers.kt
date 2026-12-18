package com.profpay.data.transfer.service

import com.profpay.core.tron.model.Trc20TransactionData

internal const val USDT_CONTRACT_ADDRESS = "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t"

// Название токена произвольно. Проверяем адрес контракта и в ответе, даже если API принял фильтр.
internal fun Trc20TransactionData.isUsdtTransfer(): Boolean =
    type == "Transfer" && tokenInfo?.address == USDT_CONTRACT_ADDRESS &&
        tokenInfo?.decimals == 6 && value.toBigIntegerOrNull()?.signum() == 1
