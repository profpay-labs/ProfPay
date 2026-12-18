package com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet

import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import com.profpay.wallet.presentation.viewmodel.wallet.send.RecipientStatus
import com.profpay.wallet.presentation.viewmodel.wallet.send.TransferReview
import java.math.BigDecimal
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TransferReviewTest {
    private val rate = BigDecimal("0.28")
    private val active = RecipientStatus(isContract = false, isActivated = true, activationFee = null)
    private val trx = ModelTransferFromBS(
        amount = BigDecimal("18"),
        tokenName = TokenName.TRX,
        addressReceiver = "receiver",
        addressSender = "sender",
        commission = BigDecimal("0.27"),
        addressWithTokens = null,
        commissionResult = EstimateCommissionResult.EMPTY,
    )

    @Test
    fun checksMustFinishBeforeConfirmation() {
        val review = TransferReview(trx)

        assertFalse(review.canConfirm)
        assertNull(review.receivedAmount)
        assertNull(review.totalUsd(rate))
    }

    @Test
    fun trxCostsComeOutOfTheAmountOnlyOnce() {
        val review = TransferReview(trx, active)
        val newAddress = review.copy(recipient = active.copy(isActivated = false, activationFee = BigDecimal.ONE))

        assertEquals(BigDecimal("17.73"), review.receivedAmount)
        assertEquals(BigDecimal("16.73"), newAddress.receivedAmount)
        assertEquals(BigDecimal("5.04"), review.totalUsd(rate))
        assertEquals(review.totalUsd(rate), newAddress.totalUsd(rate))
    }

    @Test
    fun usdtCommissionIsConvertedBeforeAddingAndRoundedOnlyForDisplay() {
        val transfer = trx.copy(tokenName = TokenName.USDT, amount = BigDecimal("150"), commission = BigDecimal("6.42"))
        val review = TransferReview(transfer, active)

        assertEquals(transfer.amount, review.receivedAmount)
        assertEquals(BigDecimal("151.7976"), review.totalUsd(rate))
        assertNull(review.totalUsd(BigDecimal.ZERO))
        assertNull(TransferReview(trx, active).totalUsd(BigDecimal.ZERO))
    }

    @Test
    fun oneSunMustRemainAfterAllDeductions() {
        val address = active.copy(isActivated = false, activationFee = BigDecimal.ONE)

        assertFalse(TransferReview(trx.copy(amount = BigDecimal("1.27")), address).canConfirm)
        assertFalse(TransferReview(trx.copy(amount = BigDecimal("0.000001")), address).canConfirm)
        assertTrue(TransferReview(trx.copy(amount = BigDecimal("1.270001")), address).canConfirm)
    }
}
