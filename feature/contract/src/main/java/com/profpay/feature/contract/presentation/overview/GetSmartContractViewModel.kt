package com.profpay.feature.contract.presentation.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.tron.Tron
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.operation.ContractDeployment
import com.profpay.domain.contract.operation.ContractDeploymentResult
import com.profpay.domain.contract.operation.DealOperationResult
import com.profpay.domain.contract.operation.DealOperations
import com.profpay.domain.contract.repository.DealsRepository
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.feature.contract.presentation.deal.ContractModalState
import com.profpay.feature.contract.presentation.deal.SmartContractButtonType
import com.profpay.feature.contract.presentation.deal.toCardState
import com.profpay.feature.contract.presentation.deployment.EstimateResourcePriceResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.BigInteger
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CONTRACT_WALLET_ID = 1L

@HiltViewModel
class GetSmartContractViewModel
@Inject
constructor(
    private val dealsRepository: DealsRepository,
    private val deployment: ContractDeployment,
    private val dealOperations: DealOperations,
    private val addressLocalRepository: AddressLocalRepository,
    private val smartContractLocalRepository: SmartContractLocalRepository,
    private val walletProfiles: WalletProfileLocalRepository,
    private val tron: Tron,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val network: NetworkMonitor,
    appState: AppStateRepository,
) : ViewModel() {

    private val _overview = MutableStateFlow<ContractOverview?>(null)
    internal val overview = _overview.asStateFlow()

    private val profile = appState.observeAppState().map { it as? AppState.Registered }
    internal val appId = profile.map { it?.appId.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    internal val cards = combine(dealsRepository.deals, profile) { deals, registered ->
        if (registered == null) emptyList() else deals.map { it.toCardState(registered.userId) }
    }
        .flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val modal = MutableStateFlow<ContractModalState>(ContractModalState.Hidden)
    internal val stateModal = modal.asStateFlow()

    private val running = MutableStateFlow(false)
    internal val operationRunning = running.asStateFlow()

    private val notices = Channel<String>(Channel.BUFFERED)
    internal val feedback = notices.receiveAsFlow()

    private var quoteJob: Job? = null
    private val _stateEstimateResourcePrice =
        MutableStateFlow(EstimateResourcePriceResult(commission = 0))
    internal val stateEstimateResourcePrice: StateFlow<EstimateResourcePriceResult> =
        _stateEstimateResourcePrice.asStateFlow()

    init {
        viewModelScope.launch(ioDispatcher) {
            network.state.map { it.issue == null }.distinctUntilChanged().collectLatest { online ->
                if (online) dealsRepository.refresh()
            }
        }

        viewModelScope.launch(ioDispatcher) {
            combine(smartContractLocalRepository.observe(), network.state) { contract, state ->
                contract to (state.issue == null)
            }.distinctUntilChanged().collectLatest { (contract, online) ->
                loadOverview(contract, online)
            }
        }
    }

    private suspend fun loadOverview(contract: SmartContractLocal?, online: Boolean) = coroutineScope {
        if (contract == null) {
            // Выпуск использует тот же кошелёк, что и расчёт комиссии.
            val name = walletProfiles.getNameById(CONTRACT_WALLET_ID).orEmpty()
            _overview.value = ContractOverview(walletName = name)
            if (!online || name.isEmpty()) return@coroutineScope

            val address = addressLocalRepository.getGeneralAddressByWalletId(CONTRACT_WALLET_ID)
            val activated = readTron("Проверка активации") {
                tron.addressUtilities.isAddressActivated(address)
            }
            _overview.value = ContractOverview(walletName = name, activated = activated)
            return@coroutineScope
        }

        val address = contract.contractAddress
        if (_overview.value?.address != address) _overview.value = ContractOverview(address = address)
        if (!online) return@coroutineScope

        launch {
            val balance = readTron("Баланс контракта") {
                tron.addressUtilities.getUsdtBalance(address).toTokenAmount()
            }
            _overview.update { it?.copy(balance = balance) }
        }
        launch {
            val counts = readTron("Статистика контракта") {
                tron.smartContracts.multiSigRead.getContractStats(
                    ownerAddress = contract.ownerAddress.ifBlank { address },
                    privateKey = "",
                    contractAddress = address,
                )
            }
            _overview.update { it?.copy(openDeals = counts?.first, closedDeals = counts?.second) }
        }
    }

    private suspend fun <T> readTron(operation: String, read: suspend () -> T): T? = try {
        read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        android.util.Log.w("Contract", "Не удалось получить данные TRON. $operation (${error.javaClass.simpleName})")
        null
    }

    internal fun refreshDeals() {
        viewModelScope.launch(ioDispatcher) {
            dealsRepository.refresh()
        }
    }

    internal fun showDealConfirmation(action: SmartContractButtonType, deal: Deal) {
        if (!running.value) modal.value = ContractModalState.Confirmation(action, deal)
    }

    internal fun dismissDealWindow() {
        if (!running.value) modal.value = ContractModalState.Hidden
    }

    internal fun getResourceQuote() {
        quoteJob?.cancel()
        _stateEstimateResourcePrice.value = EstimateResourcePriceResult(commission = 0, isLoading = true)

        quoteJob = viewModelScope.launch {
            val commission = withContext(ioDispatcher) {
                readTron("Расчёт комиссии контракта") { deployment.quote().getOrThrow() }
            }

            _stateEstimateResourcePrice.value = EstimateResourcePriceResult(commission = commission ?: 0L)
        }
    }

    internal fun submitDealAction() {
        val confirmation = modal.value as? ContractModalState.Confirmation ?: return
        val progress = when (confirmation.action) {
            SmartContractButtonType.ACCEPT -> "Подтверждение исполнения условий договора"
            SmartContractButtonType.REJECT -> "Отправляем запрос по сделке…"
        }

        runOperation {
            modal.value = ContractModalState.Progress(progress)
            val result = withContext(ioDispatcher) {
                when (confirmation.action) {
                    SmartContractButtonType.ACCEPT -> dealOperations.complete(confirmation.deal)
                    SmartContractButtonType.REJECT -> dealOperations.reject(confirmation.deal)
                }
            }

            showDealResult(confirmation.deal, result)
        }
    }

    internal fun submitExpertDecision(seller: BigInteger, buyer: BigInteger) {
        val amounts = modal.value as? ContractModalState.ExpertAmounts ?: return

        runOperation {
            modal.value = ContractModalState.Progress("Установка новых условий для контракта")
            val result = withContext(ioDispatcher) { dealOperations.setExpertDecision(amounts.deal, seller, buyer) }

            showDealResult(amounts.deal, result)
        }
    }

    private suspend fun showDealResult(deal: Deal, result: DealOperationResult) {
        modal.value = ContractModalState.Hidden

        when (result) {
            DealOperationResult.ACCEPTED -> withContext(ioDispatcher) { dealsRepository.refresh() }
            DealOperationResult.EXPERT_AMOUNTS_REQUIRED -> modal.value = ContractModalState.ExpertAmounts(deal)
            DealOperationResult.INVALID_AMOUNTS -> {
                modal.value = ContractModalState.ExpertAmounts(deal)
                notices.send("Суммы должны совпадать с суммой сделки.")
            }
            DealOperationResult.INVALID_STATE -> notices.send("Действие недоступно для текущего состояния сделки.")
            DealOperationResult.ESTIMATE_UNAVAILABLE -> notices.send("Не удалось рассчитать расходы операции.")
            DealOperationResult.SUBMISSION_UNAVAILABLE -> notices.send("Отправка операции сейчас недоступна.")
            DealOperationResult.RESPONSE_UNCONFIRMED -> {
                notices.send("Уточните статус сделки перед повтором.")
                withContext(ioDispatcher) { dealsRepository.refresh() }
            }
        }
    }

    internal fun deploySmartContract(commission: BigDecimal) {
        runOperation {
            val result = withContext(ioDispatcher) { deployment.check(commission) }
            val message = when (result) {
                ContractDeploymentResult.MISSING_ADDRESS -> "Не найден адрес кошелька или Системного TRX."
                ContractDeploymentResult.INSUFFICIENT_TRX -> "Недостаточно средств на Системном TRX."
                ContractDeploymentResult.QUOTE_UNAVAILABLE -> "Не удалось проверить комиссию."
                ContractDeploymentResult.SUBMISSION_UNAVAILABLE -> "Создание и перевыпуск контракта сейчас недоступны."
            }

            notices.send(message)
        }
    }

    private fun runOperation(block: suspend () -> Unit) {
        if (network.state.value.issue != null || !running.compareAndSet(false, true)) return

        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("Contract", "Не удалось выполнить операцию (${error.javaClass.simpleName})")
                notices.send("Не удалось выполнить операцию. Проверьте текущее состояние сделки.")
            } finally {
                if (modal.value is ContractModalState.Progress) modal.value = ContractModalState.Hidden
                running.value = false
            }
        }
    }
}
