package com.profpay.data.contract.repository

import android.util.Log
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.repository.ContractRepository
import com.profpay.domain.contract.repository.DealsRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Кэш последнего успешно загруженного списка сделок. */
@Singleton
internal class DealsStore @Inject constructor(
    private val contractRepository: ContractRepository,
    private val profileLocalRepository: ProfileLocalRepository,
) : DealsRepository {
    private val _deals = MutableStateFlow<List<Deal>>(emptyList())
    override val deals: StateFlow<List<Deal>> = _deals.asStateFlow()

    override suspend fun refresh(): Result<Unit> =
        contractRepository.getUserDeals(profileLocalRepository.getUserId())
            .onSuccess { _deals.value = it.deals }
            .onFailure { it.message?.let { msg -> Log.e("DealsStore", msg) } }
            .map { }
}
