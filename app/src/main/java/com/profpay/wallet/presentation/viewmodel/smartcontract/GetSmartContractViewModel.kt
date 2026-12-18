package com.profpay.wallet.presentation.viewmodel.smartcontract

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.tron.Tron
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.contract.repository.DealsStore
import com.profpay.domain.config.repository.ConfigRepository
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.local.SmartContractLocal
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.transfer.model.EstimateCommissionParams
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.ProcessSmartContractUseCase
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.estimate.ProcessContractEstimatorUseCase
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.estimate.TransactionEstimatorResult
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import javax.inject.Inject

private const val CONTRACT_WALLET_ID = 1L

@HiltViewModel
class GetSmartContractViewModel
@Inject
constructor(
    private val transferRepository: TransferRepository,
    private val dealsStore: DealsStore,
    modalStateHolder: SmartContractModalStateHolder,
    private val profileLocalRepository: ProfileLocalRepository,
    private val processSmartContractUseCase: ProcessSmartContractUseCase,
    private val processContractEstimatorUseCase: ProcessContractEstimatorUseCase,
    private val addressLocalRepository: AddressLocalRepository,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val smartContractLocalRepository: SmartContractLocalRepository,
    private val walletProfiles: WalletProfileLocalRepository,
    private val tron: Tron,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val configRepository: ConfigRepository,
    private val network: NetworkMonitor,
    appState: AppStateRepository,
) : ViewModel() {

    private val _overview = MutableStateFlow<ContractOverview?>(null)
    internal val overview = _overview.asStateFlow()

    private val profile = appState.observeAppState().map { it as? AppState.Registered }
    val appId = profile.map { it?.appId.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    internal val cards = combine(dealsStore.deals, profile) { deals, registered ->
        if (registered == null) emptyList() else deals.map { it.toCardState(registered.userId) }
    }
        .flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Модалка подтверждения действия (открывается по кнопке на карточке сделки). */
    private val _confirmationModal = MutableStateFlow(SmartContractModalData.Hidden)

    /**
     * Единое состояние модалки для экрана:
     * прогресс операции имеет приоритет над модалкой подтверждения.
     */
    val stateModal: StateFlow<SmartContractModalData> =
        combine(_confirmationModal, modalStateHolder.state) { confirmation, progress ->
            if (progress.isVisible) {
                SmartContractModalData(isActive = true, text = progress.message)
            } else {
                confirmation
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SmartContractModalData.Hidden,
        )

    private var quoteJob: Job? = null
    private val _stateEstimateResourcePrice =
        MutableStateFlow(EstimateResourcePriceResult(commission = 0))
    val stateEstimateResourcePrice: StateFlow<EstimateResourcePriceResult> =
        _stateEstimateResourcePrice.asStateFlow()

    init {
        viewModelScope.launch(ioDispatcher) {
            network.state.map { it.issue == null }.distinctUntilChanged().collectLatest { online ->
                if (online) dealsStore.refresh()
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

    fun refreshDeals() {
        viewModelScope.launch(ioDispatcher) {
            dealsStore.refresh()
        }
    }

    fun setSmartContractModalActive(
        isActive: Boolean,
        buttonType: SmartContractButtonType?,
        deal: Deal?,
    ) {
        _confirmationModal.value =
            if (isActive) {
                SmartContractModalData(
                    isActive = true,
                    text = "",
                    buttonType = buttonType,
                    deal = deal,
                )
            } else {
                SmartContractModalData.Hidden
            }
    }

    fun getResourceQuote(energy: Long, bandwidth: Long) {
        // При повторном открытии нельзя подтверждать сумму из прошлого расчёта.
        quoteJob?.cancel()
        _stateEstimateResourcePrice.value = EstimateResourcePriceResult(commission = 0, isLoading = true)

        quoteJob = viewModelScope.launch {
            val commission = withContext(ioDispatcher) {
                readTron("Расчёт комиссии контракта") {
                    val params = EstimateCommissionParams(
                        userId = profileLocalRepository.getUserId(),
                        address = addressLocalRepository.getGeneralAddressByWalletId(CONTRACT_WALLET_ID),
                        energyRequired = energy,
                        bandwidthRequired = bandwidth,
                    )

                    transferRepository.estimateCommission(params)
                        .onFailure { if (it !is CancellationException) Sentry.captureException(it) }
                        .getOrThrow().commissionSun
                }
            }

            _stateEstimateResourcePrice.value = EstimateResourcePriceResult(commission = commission ?: 0L)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    suspend fun completeContract(
        commission: BigDecimal,
        deal: Deal,
    ): CompleteReturnData {
        val result =
            processSmartContractUseCase.processCompleteSmartContract(
                commission = commission,
                deal = deal,
            )
        onContractActionFinished()
        return result
    }

    suspend fun rejectContract(
        commission: BigDecimal,
        deal: Deal,
    ): CompleteReturnData {
        val result =
            processSmartContractUseCase.processRejectSmartContract(
                commission = commission,
                deal = deal,
            )
        onContractActionFinished()
        return result
    }

    suspend fun estimateCompleteContract(deal: Deal): TransactionEstimatorResult? =
        processContractEstimatorUseCase.processCompleteSmartContract(deal = deal)

    suspend fun estimateRejectContract(deal: Deal): TransactionEstimatorResult? =
        processContractEstimatorUseCase.processRejectSmartContract(deal = deal)

    suspend fun expertSetDecision(
        deal: Deal,
        sellerValue: BigInteger,
        buyerValue: BigInteger,
    ) {
        processSmartContractUseCase.expertSetDecision(
            deal = deal,
            sellerValue = sellerValue,
            buyerValue = buyerValue,
        )
        onContractActionFinished()
    }

    /** Закрыть модалку подтверждения и обновить список сделок после операции. */
    private suspend fun onContractActionFinished() {
        _confirmationModal.value = SmartContractModalData.Hidden
        dealsStore.refresh()
    }

    fun deploySmartContract(
        commission: BigDecimal,
        energy: Long,
        bandwidth: Long,
    ) = viewModelScope.launch(ioDispatcher) {
        if (network.state.value.issue != null) return@launch

        val address = addressLocalRepository.getGeneralAddressByWalletId(CONTRACT_WALLET_ID)
        val centralAddressEntity = centralAddressLocalRepository.get()
        val addressEntity = addressLocalRepository.getByAddress(address)

        if (centralAddressEntity == null || addressEntity == null) return@launch

        val centralAddressBalance = try {
            tron.addressUtilities.getTrxBalance(centralAddressEntity.address)
        } catch (e: TronUnavailableException) {
            android.util.Log.w("Contract", "Сеть TRON недоступна. Операция не начата")
            return@launch
        }
        if (centralAddressBalance.toTokenAmount() < commission) return@launch

        val trxFeeAddress = configRepository.getFeeConfiguration().fold(
            onSuccess = { it.trxFeeAddress },
            onFailure = {
                Sentry.captureException(it)
                return@launch
            },
        )

        // TODO: собрать DeployContractParams (подпись деплой-транзакции и комиссии
        //  через tron.smartContracts / tron.transactions с trxFeeAddress)
        //  и вызвать contractRepository.deployContract(params)
    }
}

internal data class ContractOverview(
    val walletName: String = "",
    val activated: Boolean? = null,
    val address: String? = null,
    val balance: BigDecimal? = null,
    val openDeals: String? = null,
    val closedDeals: String? = null,
)
