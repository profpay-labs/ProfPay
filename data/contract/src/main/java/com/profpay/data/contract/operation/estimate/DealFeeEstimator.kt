package com.profpay.data.contract.operation.estimate

import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.getOppositeUserId
import com.profpay.domain.contract.model.isBuyerNotDeposited
import com.profpay.domain.contract.model.isBuyerRequestInitialized
import com.profpay.domain.contract.model.isContractAwaitingUserConfirmation
import com.profpay.domain.contract.model.isDisputeNotAgreed
import com.profpay.domain.contract.model.isDisputeNotDeclined
import com.profpay.domain.contract.model.isExpertNotDecision
import com.profpay.domain.contract.model.isSellerNotPayedExpertFee
import javax.inject.Inject

internal class DealFeeEstimator @Inject constructor(
    private val transactions: TransactionFeeEstimator,
) {
    suspend fun complete(deal: Deal, userId: Long): TransactionEstimatorResult? {
        return when {
            isBuyerRequestInitialized(deal, userId) ->
                transactions.createDeal(deal)
            isBuyerNotDeposited(deal, userId) ->
                transactions.approveAndDepositDeal(deal)
            isSellerNotPayedExpertFee(deal, userId) ->
                transactions.approveAndPaySellerExpertFee(deal, userId)
            isContractAwaitingUserConfirmation(deal, userId) ->
                transactions.confirmDeal(deal, userId)
            isExpertNotDecision(deal, userId) ->
                null
            isDisputeNotAgreed(deal, userId) ->
                transactions.voteOnDisputeResolution(deal, userId)
            else ->
                TransactionEstimatorResult.Error(EstimateType.DEFAULT, "Unknown contract state")
        }
    }

    suspend fun reject(deal: Deal, userId: Long): TransactionEstimatorResult? {
        return when {
            isBuyerRequestInitialized(deal, userId) ->
                null
            isBuyerNotDeposited(deal, userId) ->
                transactions.rejectCancelDeal(deal, userId)
            isSellerNotPayedExpertFee(deal, userId) ||
                    isSellerNotPayedExpertFee(
                        deal,
                        getOppositeUserId(deal, userId),
                    ) ->
                transactions.rejectCancelDeal(deal, userId)
            isContractAwaitingUserConfirmation(deal, userId) ->
                transactions.executeDisputed(deal, userId)
            isDisputeNotDeclined(deal, userId) ->
                transactions.declineDisputeResolution(deal, userId)
            else ->
                TransactionEstimatorResult.Error(EstimateType.DEFAULT, "Unknown contract state")
        }
    }

    suspend fun expertDecision(deal: Deal, userId: Long, seller: Long, buyer: Long): TransactionEstimatorResult =
        transactions.assignDecisionAdminAndSetAmounts(deal, userId, seller, buyer)
}
