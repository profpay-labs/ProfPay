package com.profpay.data.transfer.service

import com.profpay.core.database.AppDatabase
import com.profpay.core.tron.impl.TransferReceiptVerifier
import com.profpay.core.tron.impl.TransferClaim
import com.profpay.core.tron.impl.TransferVerification
import java.math.BigInteger
import javax.inject.Inject

class VerifyReserveFunding @Inject constructor(
    private val database: AppDatabase,
    private val verifier: TransferReceiptVerifier,
) {
    suspend fun availableBalance(address: String): BigInteger? {
        val credit = database.getTransactionsDao().latestReserveCredit(address) ?: return null
        val claim = TransferClaim(
            credit.txId, credit.eventKey.ifBlank { "legacy" }, credit.senderAddress,
            credit.receiverAddress, credit.tokenName, credit.amount, credit.timestamp,
        )
        if (verifier.verify(claim) !is TransferVerification.Confirmed) return null

        return verifier.confirmedTrxBalance(address)
    }
}
