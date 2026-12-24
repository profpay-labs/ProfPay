package com.profpay.data.contract.repository

import android.util.Log
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.tron.Tron
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.repository.ContractDealCounts
import com.profpay.domain.contract.repository.ContractOverviewReader
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runInterruptible

internal class ContractOverviewReaderImpl @Inject constructor(private val tron: Tron) : ContractOverviewReader {
    override suspend fun isWalletActivated(address: String) = read("Проверка активации") {
        tron.addressUtilities.isAddressActivated(address)
    }

    override suspend fun balance(address: String) = read("Баланс контракта") {
        runInterruptible { tron.addressUtilities.getUsdtBalance(address).toTokenAmount() }
    }

    override suspend fun counts(contract: SmartContractLocal) = read("Статистика контракта") {
        runInterruptible {
            val (open, closed) = tron.smartContracts.multiSigRead.getContractStats(
                ownerAddress = contract.ownerAddress.ifBlank { contract.contractAddress },
                privateKey = "",
                contractAddress = contract.contractAddress,
            )
            ContractDealCounts(open, closed)
        }
    }

    private suspend fun <T> read(operation: String, load: suspend () -> T): T? = try {
        load()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w("Contract", "Не удалось получить данные TRON. $operation (${error.javaClass.simpleName})")
        null
    }
}
