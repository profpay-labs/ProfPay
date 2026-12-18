package com.profpay.wallet.presentation.viewmodel.smartcontract

import com.profpay.domain.contract.model.AgreementStatus
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealBlockchainData
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.domain.contract.model.DisputeStatus
import com.profpay.domain.contract.model.PaymentStatus
import com.profpay.domain.contract.model.UserTier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DealCardStateTest {
    private val tier = UserTier("Standard", "standard", 1)
    private val buyer = DealParticipant(1, 1000001, "buyer", "TBuyr0000000000000000000000005gH4p", tier)
    private val seller = DealParticipant(2, 1000002, "alex_work", "TSell000000000000000000000000R3kP7", tier)
    private val data = DealBlockchainData(
        seller.walletAddress, buyer.walletAddress, 125_500_000, 0, false, 2_500_000,
        PaymentStatus(true, true), AgreementStatus(false, false, false),
    )
    private val deal = Deal(
        19, 3, 5, "TQ6d7000000000000000000000000m6Y9e", data.amount, buyer, seller, emptyList(), data, null,
    )

    @Test
    fun onlyBuyerCanStartAPendingDealWithoutBlockchainData() {
        val pending = deal.copy(blockchainDealId = 0, blockchainData = null)
        val card = pending.toCardState(buyer.userId)

        assertEquals("Создать", card.accept)
        assertEquals("Отменить", card.reject)
        assertNull(card.feeShare)
        assertEquals(seller, card.counterparty)
        assertReadOnly(pending.toCardState(seller.userId))
    }

    @Test
    fun missingChainDataAndCompletedDealsCannotBeSubmitted() {
        val missing = deal.copy(blockchainData = null)
        val finished = deal.copy(blockchainData = data.copy(ended = true))
        val partial = deal.copy(blockchainData = data.copy(agreementStatus = AgreementStatus(false, false, true)))

        for (item in listOf(missing, finished, partial)) {
            assertReadOnly(item.toCardState(buyer.userId))
            assertReadOnly(item.toCardState(seller.userId))
        }
    }

    @Test
    fun feeNoticeAndDepositFollowThePayingParticipant() {
        val deposit = deal.copy(blockchainData = data.copy(paymentStatus = PaymentStatus(false, false)))
        val payment = deal.copy(blockchainData = data.copy(paymentStatus = PaymentStatus(true, false)))

        val buyerCard = deposit.toCardState(buyer.userId)
        assertEquals("Пополнить", buyerCard.accept)
        assertTrue(buyerCard.showFeeNotice)
        assertEquals("1.25", buyerCard.feeShare?.stripTrailingZeros()?.toPlainString())
        assertReadOnly(deposit.toCardState(seller.userId))

        val sellerCard = payment.toCardState(seller.userId)
        assertEquals("Оплатить", sellerCard.accept)
        assertTrue(sellerCard.showFeeNotice)
        assertEquals(buyer, sellerCard.counterparty)
        assertReadOnly(payment.toCardState(buyer.userId))
    }

    @Test
    fun onlyParticipantWhoHasNotAgreedCanConfirm() {
        val confirmed = deal.copy(blockchainData = data.copy(agreementStatus = AgreementStatus(false, true, false)))
        val waiting = confirmed.toCardState(seller.userId)

        assertEquals("Отправить", waiting.accept)
        assertEquals("Открыть спор", waiting.reject)
        assertFalse(waiting.showFeeNotice)
        assertReadOnly(confirmed.toCardState(buyer.userId))
    }

    @Test
    fun expertDecisionAndVotesRespectRoleAndPreviouslyCastVote() {
        val expert = DealParticipant(3, 1000003, "expert", "expert-address", tier)
        val dispute = DisputeStatus(
            "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb", 0, 0, emptyList(), false, false, 0, emptyList(), false, false, 0,
        )
        val disputed = deal.copy(
            blockchainData = data.copy(agreementStatus = AgreementStatus(false, false, true)),
            admins = listOf(expert),
            disputeStatus = dispute,
        )

        val expertCard = disputed.toCardState(expert.userId)
        assertEquals("Подтвердить", expertCard.accept)
        assertNull(expertCard.reject)

        val proposed = disputed.copy(disputeStatus = dispute.copy(decisionAdmin = expert.walletAddress, buyerAgreed = true))
        val voted = proposed.toCardState(buyer.userId)
        assertNull(voted.accept)
        assertEquals("Отклонить", voted.reject)
        assertEquals("Подтвердить", proposed.toCardState(seller.userId).accept)
    }

    private fun assertReadOnly(card: DealCardState) {
        assertNull(card.accept)
        assertNull(card.reject)
    }
}
