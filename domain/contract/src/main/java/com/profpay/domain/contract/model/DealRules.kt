package com.profpay.domain.contract.model

private const val TRON_ADDRESS_ZERO = "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb"

fun isBuyerRequestInitialized(deal: Deal, userId: Long): Boolean =
    deal.buyer.userId == userId && deal.blockchainDealId == 0L

fun isBuyerNotDeposited(deal: Deal, userId: Long): Boolean =
    deal.buyer.userId == userId &&
        deal.blockchainDealId != 0L &&
        deal.blockchainData?.paymentStatus?.buyerDepositAndExpertFeePaid == false

fun isSellerNotPayedExpertFee(deal: Deal, userId: Long): Boolean {
    val data = deal.blockchainData ?: return false
    val payment = data.paymentStatus

    return deal.seller.userId == userId &&
        deal.blockchainDealId != 0L &&
        !payment.sellerExpertFeePaid &&
        payment.buyerDepositAndExpertFeePaid &&
        !data.agreementStatus.disputed
}

fun isContractAwaitingUserConfirmation(deal: Deal, userId: Long): Boolean {
    val data = deal.blockchainData ?: return false
    val payment = data.paymentStatus
    val agreement = data.agreementStatus

    val awaitingBuyer = deal.buyer.userId == userId && !agreement.buyerAgreed
    val awaitingSeller = deal.seller.userId == userId && !agreement.sellerAgreed

    return (awaitingBuyer || awaitingSeller) &&
        payment.sellerExpertFeePaid && payment.buyerDepositAndExpertFeePaid &&
        !agreement.disputed
}

fun isAddressZero(address: String): Boolean = address == TRON_ADDRESS_ZERO

fun isExpertNotDecision(deal: Deal, userId: Long): Boolean {
    val dispute = deal.disputeStatus ?: return false

    return deal.blockchainDealId != 0L &&
        deal.blockchainData?.agreementStatus?.disputed == true &&
        isAddressZero(dispute.decisionAdmin) &&
        deal.admins.any { it.userId == userId }
}

fun isDisputeNotAgreed(deal: Deal, userId: Long): Boolean {
    val dispute = deal.disputeStatus ?: return false
    if (deal.blockchainData?.agreementStatus?.disputed != true) return false

    val expert = deal.admins.firstOrNull { it.userId == userId }
    val awaitingExpert = deal.blockchainDealId != 0L &&
        !isAddressZero(dispute.decisionAdmin) &&
        expert != null && expert.walletAddress !in dispute.adminsAgreed

    return awaitingExpert ||
        (deal.seller.userId == userId && !dispute.sellerAgreed) ||
        (deal.buyer.userId == userId && !dispute.buyerAgreed)
}

fun isDisputeNotDeclined(deal: Deal, userId: Long): Boolean {
    val dispute = deal.disputeStatus ?: return false
    if (deal.blockchainData?.agreementStatus?.disputed != true) return false

    val expert = deal.admins.firstOrNull { it.userId == userId }
    val awaitingExpert = deal.blockchainDealId != 0L &&
        !isAddressZero(dispute.decisionAdmin) &&
        expert != null && expert.walletAddress !in dispute.adminsDeclined

    return awaitingExpert ||
        (deal.seller.userId == userId && !dispute.sellerDeclined) ||
        (deal.buyer.userId == userId && !dispute.buyerDeclined)
}

fun getOppositeUserId(deal: Deal, userId: Long): Long =
    if (deal.buyer.userId == userId) deal.seller.userId else deal.buyer.userId
