package com.profpay.data.contract.operation

import com.profpay.data.contract.operation.estimate.DealFeeEstimator
import com.profpay.data.contract.operation.estimate.TransactionEstimatorResult
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealChangeStatus
import com.profpay.domain.contract.model.isBuyerRequestInitialized
import com.profpay.domain.contract.model.isExpertNotDecision
import com.profpay.domain.contract.model.params.DealStatusChangeParams
import com.profpay.domain.contract.operation.DealOperationResult
import com.profpay.domain.contract.operation.DealOperations
import com.profpay.domain.contract.repository.ContractRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import java.math.BigInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

internal class DealOperationsImpl @Inject constructor(
    private val contracts: ContractRepository,
    private val profiles: ProfileLocalRepository,
    private val fees: DealFeeEstimator,
) : DealOperations {
    override suspend fun complete(deal: Deal): DealOperationResult {
        val userId = profiles.getUserId()
        if (!deal.canAct(userId)) return DealOperationResult.INVALID_STATE

        if (deal.blockchainDealId != 0L && isExpertNotDecision(deal, userId)) {
            return DealOperationResult.EXPERT_AMOUNTS_REQUIRED
        }

        return fees.complete(deal, userId).submissionResult()
    }

    override suspend fun reject(deal: Deal): DealOperationResult {
        val userId = profiles.getUserId()
        if (!deal.canAct(userId)) return DealOperationResult.INVALID_STATE

        if (isBuyerRequestInitialized(deal, userId)) {
            return contracts.processDealStatusChange(
                DealStatusChangeParams(
                    dealId = deal.dealId,
                    blockchainDealId = deal.blockchainDealId,
                    userId = userId,
                    contractAddress = deal.contractAddress,
                    changeStatus = DealChangeStatus.BUYER_DELETE_CONTRACT,
                ),
            ).fold(
                onSuccess = { DealOperationResult.ACCEPTED },
                onFailure = {
                    if (it is CancellationException) throw it
                    DealOperationResult.RESPONSE_UNCONFIRMED
                },
            )
        }

        return fees.reject(deal, userId).submissionResult()
    }

    override suspend fun setExpertDecision(deal: Deal, seller: BigInteger, buyer: BigInteger): DealOperationResult {
        val userId = profiles.getUserId()
        if (deal.blockchainDealId == 0L || !deal.canAct(userId) || !isExpertNotDecision(deal, userId)) {
            return DealOperationResult.INVALID_STATE
        }

        if (seller.signum() < 0 || buyer.signum() < 0 || seller + buyer != deal.amount.toBigInteger()) {
            return DealOperationResult.INVALID_AMOUNTS
        }

        return fees.expertDecision(deal, userId, seller.longValueExact(), buyer.longValueExact()).submissionResult()
    }

    private fun Deal.canAct(userId: Long): Boolean {
        if (userId != buyer.userId && userId != seller.userId && admins.none { it.userId == userId }) return false
        if (blockchainDealId == 0L) return userId == buyer.userId

        val data = blockchainData ?: return false
        return !data.ended && (!data.agreementStatus.disputed || disputeStatus != null)
    }

    private fun TransactionEstimatorResult?.submissionResult(): DealOperationResult = when (this) {
        // Wallet API сохраняет метаданные вызова без подписанной основной транзакции.
        is TransactionEstimatorResult.Success -> DealOperationResult.SUBMISSION_UNAVAILABLE
        else -> DealOperationResult.ESTIMATE_UNAVAILABLE
    }
}
