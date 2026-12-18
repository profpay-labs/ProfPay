package com.profpay.data.transfer.service

import com.profpay.core.tron.model.Trc20TokenInfo
import com.profpay.core.tron.model.Trc20TransactionData
import com.profpay.data.transfer.api.ConfirmedTransfer
import com.profpay.data.transfer.api.HistoryPage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryValidationTest {
    private val transfer = ConfirmedTransfer(5, "a".repeat(64), "log:0", 3, 10, "from", "to", "USDT", "1")

    @Test
    fun rejectsForeignWalletAndInvalidCursor() {
        val page = HistoryPage("wallet", listOf(transfer), true)
        page.validate("wallet", 4)
        assertThrows(IllegalArgumentException::class.java) { page.validate("other", 4) }
        assertThrows(IllegalArgumentException::class.java) { page.validate("wallet", 5) }
        assertThrows(IllegalArgumentException::class.java) { page.copy(transfers = emptyList()).validate("wallet", 4) }
        assertThrows(IllegalArgumentException::class.java) {
            page.copy(transfers = listOf(transfer, transfer.copy(id = 4))).validate("wallet", 0)
        }
    }

    @Test
    fun internalTrxNeedsACanonicalHash() {
        val key = "internal:" + "ab".repeat(32)
        val trx = transfer.copy(token = "TRX", eventKey = key)
        fun validate(item: ConfirmedTransfer) = HistoryPage("wallet", listOf(item), false).validate("wallet", 0)
        validate(trx)
        assertThrows(IllegalArgumentException::class.java) { validate(transfer.copy(eventKey = key)) }
        for (invalid in listOf("internal:6:0", "internal:" + "0".repeat(64), key.dropLast(1), key + ":0")) {
            assertThrows(IllegalArgumentException::class.java) { validate(trx.copy(eventKey = invalid)) }
        }
    }

    @Test
    fun requiresExactUsdtContractEvenWithIdenticalSymbol() {
        val token = Trc20TokenInfo("USDT", USDT_CONTRACT_ADDRESS)
        val record = Trc20TransactionData(type = "Transfer", value = "1", tokenInfo = token)
        assertTrue(record.isUsdtTransfer())
        assertFalse(record.copy(tokenInfo = token.copy(address = "imitation")).isUsdtTransfer())
        assertFalse(record.copy(tokenInfo = null).isUsdtTransfer())
        assertFalse(record.copy(type = "Approval").isUsdtTransfer())
    }
}
