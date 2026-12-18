package com.profpay.data.wallet.mapper

import com.profpay.core.database.entities.wallet.CentralAddressEntity
import com.profpay.domain.wallet.model.local.CentralAddressLocal

object CentralAddressMapper {

    fun CentralAddressEntity.toLocal(clearKey: String): CentralAddressLocal = CentralAddressLocal(
        id = centralId,
        address = address,
        publicKey = publicKey,
        privateKey = clearKey,
        trxBalance = balance,
    )

    fun CentralAddressLocal.toEntity(encryptedKey: String): CentralAddressEntity = CentralAddressEntity(
        centralId = id,
        address = address,
        publicKey = publicKey,
        privateKey = encryptedKey,
        balance = trxBalance,
    )
}
