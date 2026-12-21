package com.profpay.domain.wallet.model.local

import java.math.BigInteger

data class CentralAddressSummary(
    val address: String,
    val trxBalance: BigInteger,
    val keyAvailable: Boolean,
)
