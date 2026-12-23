package com.profpay.data.contract.operation

import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.api.TronEstimateApi
import com.profpay.core.tron.model.EstimateAssignDecisionParams
import com.profpay.core.tron.model.EstimateDealOperationParams
import com.profpay.core.tron.model.TransactionCostEstimate
import com.profpay.data.contract.operation.estimate.DealFeeEstimator
import com.profpay.data.contract.operation.estimate.TransactionFeeEstimator
import com.profpay.domain.config.model.FeeConfiguration
import com.profpay.domain.config.repository.ConfigRepository
import com.profpay.domain.contract.model.AgreementStatus
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealBlockchainData
import com.profpay.domain.contract.model.DealChangeStatus
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.domain.contract.model.DisputeStatus
import com.profpay.domain.contract.model.PaymentStatus
import com.profpay.domain.contract.model.UserTier
import com.profpay.domain.contract.model.params.DealStatusChangeParams
import com.profpay.domain.contract.model.result.DealStatusChangeResult
import com.profpay.domain.contract.operation.ContractDeploymentResult
import com.profpay.domain.contract.operation.DealOperationResult
import com.profpay.domain.contract.repository.ContractRepository
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.IOException
import java.math.BigDecimal
import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ContractOperationsTest {
    private val profiles = mockk<ProfileLocalRepository>()
    private val contracts = mockk<ContractRepository>()
    private val addresses = mockk<AddressLocalRepository>()
    private val estimates = mockk<TronEstimateApi>()
    private val tron = mockk<Tron> {
        every { this@mockk.estimates } returns this@ContractOperationsTest.estimates
    }
    private val fees = DealFeeEstimator(TransactionFeeEstimator(addresses, tron, Dispatchers.Unconfined))
    private val operations = DealOperationsImpl(contracts, profiles, fees)

    private val tier = UserTier("Standard", "standard", 1)
    private val buyer = DealParticipant(7, 101, "buyer", "buyer-address", tier)
    private val seller = DealParticipant(8, 102, "seller", "seller-address", tier)
    private val expert = DealParticipant(9, 103, "expert", "expert-address", tier)
    private val chain = DealBlockchainData(
        seller.walletAddress, buyer.walletAddress, 125_500_000, 0, false, 2_500_000,
        PaymentStatus(true, true), AgreementStatus(false, false, false),
    )
    private val deal = Deal(19, 3, 5, "contract-address", chain.amount, buyer, seller, listOf(expert), chain, null)
    private val costs = TransactionCostEstimate(25_000, 2_500_000.toBigInteger(), 315, 0.315)

    @Test
    fun deploymentAndReissueKeepTheSameFeeAndCheckTheSystemTrxBalance() = runBlocking {
        val payer = mockk<CentralAddressLocalRepository> {
            coEvery { get() } returns mockk { every { address } returns "payer" }
        }
        val config = mockk<ConfigRepository> {
            coEvery { getFeeConfiguration() } returns Result.success(FeeConfiguration("fee", 1_000_000, 1))
        }
        val transfers = mockk<TransferRepository>()
        val tronAddress = mockk<TronAddressApi>()
        coEvery { profiles.getUserId() } returns buyer.userId
        coEvery { addresses.getGeneralAddressByWalletId(1L) } returns buyer.walletAddress
        coEvery { addresses.getByAddress(buyer.walletAddress) } returns localAddress(buyer.walletAddress)
        val request = EstimateCommissionParams(buyer.userId, buyer.walletAddress, 2_401_828L, 14_600L)
        coEvery { transfers.estimateCommission(request) } returns Result.success(
            EstimateCommissionResult("2596000", emptyList(), 1),
        )
        every { tronAddress.getTrxBalance("payer") } returnsMany listOf(2_000_000.toBigInteger(), 3_000_000.toBigInteger())
        val deployment = ContractDeploymentImpl(
            transfers, profiles, addresses, payer, config, tronAddress, Dispatchers.Unconfined,
        )

        assertEquals(2_596_000L, deployment.quote().getOrThrow())
        assertEquals(ContractDeploymentResult.INSUFFICIENT_TRX, deployment.check(BigDecimal("2.596")))
        assertEquals(ContractDeploymentResult.SUBMISSION_UNAVAILABLE, deployment.check(BigDecimal("2.596")))
    }

    @Test
    fun completionAndDisputeUseTheirOriginalEstimatesWithoutSubmittingACommission() = runBlocking {
        val request = EstimateDealOperationParams(buyer.walletAddress, deal.contractAddress, deal.blockchainDealId)
        coEvery { profiles.getUserId() } returns buyer.userId
        coEvery { addresses.getByAddress(buyer.walletAddress) } returns localAddress(buyer.walletAddress)
        every { estimates.estimateVoteDeal(request) } returns costs
        every { estimates.estimateExecuteDisputed(request) } returns costs

        assertEquals(DealOperationResult.SUBMISSION_UNAVAILABLE, operations.complete(deal))
        assertEquals(DealOperationResult.SUBMISSION_UNAVAILABLE, operations.reject(deal))

        verify(exactly = 1) { estimates.estimateVoteDeal(request) }
        verify(exactly = 1) { estimates.estimateExecuteDisputed(request) }
        coVerify(exactly = 0) { contracts.callContract(any()) }
    }

    @Test
    fun deletingAnUnstartedDealReportsServerAcceptanceOrAnUnconfirmedResponse() = runBlocking {
        val pending = deal.copy(blockchainDealId = 0, blockchainData = null)
        val request = DealStatusChangeParams(
            dealId = pending.dealId,
            blockchainDealId = 0L,
            userId = buyer.userId,
            contractAddress = pending.contractAddress,
            changeStatus = DealChangeStatus.BUYER_DELETE_CONTRACT,
        )
        coEvery { profiles.getUserId() } returns buyer.userId
        coEvery { contracts.processDealStatusChange(request) } returnsMany listOf(
            Result.failure(IOException()),
            Result.success(DealStatusChangeResult(pending.dealId, "CANCELLED", false, false, 1)),
        )

        assertEquals(DealOperationResult.RESPONSE_UNCONFIRMED, operations.reject(pending))
        coVerify(exactly = 1) { contracts.processDealStatusChange(request) }

        assertEquals(DealOperationResult.ACCEPTED, operations.reject(pending))
        coVerify(exactly = 2) { contracts.processDealStatusChange(request) }
        coVerify(exactly = 0) { contracts.callContract(any()) }
    }

    @Test
    fun expertDecisionChecksAmountsAndUsesTheExpertAddressForTheQuote() = runBlocking {
        val dispute = DisputeStatus(
            "T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb", 0, 0, emptyList(), false, false, 0, emptyList(), false, false, 0,
        )
        val disputed = deal.copy(
            blockchainData = chain.copy(agreementStatus = AgreementStatus(false, false, true)),
            disputeStatus = dispute,
        )
        val request = EstimateAssignDecisionParams(
            expert.walletAddress, deal.contractAddress, deal.blockchainDealId, 100_000_000, 25_500_000,
        )
        coEvery { profiles.getUserId() } returns expert.userId
        coEvery { addresses.getByAddress(expert.walletAddress) } returns localAddress(expert.walletAddress)
        every { estimates.estimateAssignDecisionAdminAndSetAmounts(request) } returns costs

        assertEquals(DealOperationResult.EXPERT_AMOUNTS_REQUIRED, operations.complete(disputed))
        assertEquals(
            DealOperationResult.INVALID_AMOUNTS,
            operations.setExpertDecision(disputed, BigInteger.ONE, BigInteger.ZERO),
        )
        assertEquals(
            DealOperationResult.SUBMISSION_UNAVAILABLE,
            operations.setExpertDecision(disputed, 100_000_000.toBigInteger(), 25_500_000.toBigInteger()),
        )

        verify(exactly = 1) { estimates.estimateAssignDecisionAdminAndSetAmounts(request) }
        coVerify(exactly = 0) { contracts.processDisputeAction(any()) }
    }

    private fun localAddress(value: String) = mockk<WalletAddressLocal> {
        every { address } returns value
    }
}
