package com.profpay.data.contract.operation

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.config.repository.ConfigRepository
import com.profpay.domain.contract.operation.ContractDeployment
import com.profpay.domain.contract.operation.ContractDeploymentResult
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

internal class ContractDeploymentImpl @Inject constructor(
    private val transfers: TransferRepository,
    private val profiles: ProfileLocalRepository,
    private val addresses: AddressLocalRepository,
    private val centralAddresses: CentralAddressLocalRepository,
    private val config: ConfigRepository,
    private val tron: TronAddressApi,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ContractDeployment {
    override suspend fun quote(): Result<Long> = withContext(io) {
        transfers.estimateCommission(
            EstimateCommissionParams(
                userId = profiles.getUserId(),
                address = addresses.getGeneralAddressByWalletId(CONTRACT_WALLET_ID),
                energyRequired = PUBLISH_ENERGY_REQUIRED,
                bandwidthRequired = PUBLISH_BANDWIDTH_REQUIRED,
            ),
        ).map { it.commissionSun }
    }

    override suspend fun check(commission: BigDecimal): ContractDeploymentResult = withContext(io) {
        val ownerAddress = addresses.getGeneralAddressByWalletId(CONTRACT_WALLET_ID)
        val payer = centralAddresses.get()
        if (payer == null || addresses.getByAddress(ownerAddress) == null) {
            return@withContext ContractDeploymentResult.MISSING_ADDRESS
        }

        val balance = try {
            tron.getTrxBalance(payer.address).toTokenAmount()
        } catch (_: TronUnavailableException) {
            return@withContext ContractDeploymentResult.QUOTE_UNAVAILABLE
        }
        if (balance < commission) return@withContext ContractDeploymentResult.INSUFFICIENT_TRX

        val fees = config.getFeeConfiguration().getOrElse {
            if (it is CancellationException) throw it
            return@withContext ContractDeploymentResult.QUOTE_UNAVAILABLE
        }
        if (fees.trxFeeAddress.isBlank()) return@withContext ContractDeploymentResult.QUOTE_UNAVAILABLE

        // Wallet API не передаёт подписанную транзакцию деплоя обработчику.
        // Не создаём комиссионную операцию без возможности отправить основную.
        ContractDeploymentResult.SUBMISSION_UNAVAILABLE
    }

    private companion object {
        const val CONTRACT_WALLET_ID = 1L
        const val PUBLISH_ENERGY_REQUIRED = 2_401_828L
        const val PUBLISH_BANDWIDTH_REQUIRED = 14_600L
    }
}
