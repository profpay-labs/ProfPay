package com.profpay.wallet.presentation.viewmodel.wallet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.crypto.util.ByteUtils
import com.profpay.core.crypto.util.toBase64
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.tron.Tron
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.PaymentStatus
import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.DownloadAmlPdfUseCase
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.config.repository.ConfigRepository
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlFeeState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlPaymentUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlUiState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.PdfDownloadUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.toUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TXDetailsViewModel @Inject constructor(
    private val getAmlReportUseCase: GetAmlReportUseCase,
    private val processAmlPaymentUseCase: ProcessAmlPaymentUseCase,
    private val downloadAmlPdfUseCase: DownloadAmlPdfUseCase,
    private val walletProfileLocalRepository: WalletProfileLocalRepository,
    private val profileLocalRepository: ProfileLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tron: Tron,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val pendingAmlTransactionLocalRepository: PendingAmlTransactionLocalRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val configRepository: ConfigRepository,
    private val network: NetworkMonitor,
) : ViewModel() {

    private var reportJob: Job? = null

    private val _amlState = MutableStateFlow<AmlUiState>(AmlUiState.Loading)
    val amlState: StateFlow<AmlUiState> = _amlState.asStateFlow()

    private val _amlPaymentEvent = MutableStateFlow<AmlPaymentUiEvent>(AmlPaymentUiEvent.Idle)
    val amlPaymentEvent: StateFlow<AmlPaymentUiEvent> = _amlPaymentEvent.asStateFlow()

    private val _pdfDownloadEvent = MutableStateFlow<PdfDownloadUiEvent>(PdfDownloadUiEvent.Idle)
    val pdfDownloadEvent: StateFlow<PdfDownloadUiEvent> = _pdfDownloadEvent.asStateFlow()

    private val _amlFee = MutableStateFlow<AmlFeeState>(AmlFeeState.Loading)
    val amlFee = _amlFee.asStateFlow()

    private val _walletName = MutableStateFlow<String?>(null)
    val walletName: StateFlow<String?> = _walletName.asStateFlow()

    private val _trxUsdtRate = MutableStateFlow(0.0)
    val trxUsdtRate: StateFlow<Double> = _trxUsdtRate.asStateFlow()

    fun observeTransaction(id: Long): Flow<Transaction> = transactionLocalRepository.observeById(id)

    fun loadWallet(walletId: Long) = viewModelScope.launch(ioDispatcher) {
        _walletName.value = walletProfileLocalRepository.getNameById(walletId)
        _trxUsdtRate.value = exchangeRatesLocalRepository.getRate(BinanceSymbol.TRX_USDT.symbol)
    }

    fun loadAmlFee() = viewModelScope.launch(ioDispatcher) {
        _amlFee.value = AmlFeeState.Loading
        val fee = configRepository.getFeeConfiguration().getOrNull()?.amlFee
        _amlFee.value = if (fee != null && fee > 0) AmlFeeState.Ready(fee) else AmlFeeState.Unavailable
    }

    fun loadAmlReport(tx: Transaction) {
        if (_amlPaymentEvent.value == AmlPaymentUiEvent.Loading || reportJob?.isActive == true) return

        val previous = _amlState.value as? AmlUiState.Success
        _amlState.value = AmlUiState.Loading
        reportJob = viewModelScope.launch(ioDispatcher) {
            val userId = try {
                profileLocalRepository.getUserId()
            } catch (_: NoSuchElementException) {
                _amlState.value = AmlUiState.Error("Не удалось найти профиль кошелька")
                return@launch
            }

            val result = getAmlReportUseCase(
                userId = userId,
                address = tx.receiverAddress,
                txHash = tx.txId,
                tokenName = tx.tokenName,
            )

            val pending = pendingAmlTransactionLocalRepository.exists(tx.txId)
            val next = result.fold(
                onSuccess = { it.toUiState(pending) },
                onFailure = { error ->
                    when (error) {
                        is CancellationException -> throw error
                        is AmlError.ReportNotFound -> if (pending) AmlUiState.Pending else AmlUiState.Missing
                        is AmlError.ProviderUnavailable -> AmlUiState.Error("Сервис AML временно недоступен")
                        else -> AmlUiState.Error("Не удалось загрузить отчёт. Попробуйте ещё раз.")
                    }
                },
            )

            // Во время перевыпуска сохраняем доступ к последнему готовому PDF.
            _amlState.value = if (next == AmlUiState.Pending && previous != null) {
                previous.copy(renewing = true)
            } else {
                next
            }
        }
    }

    fun processAmlPayment(tx: Transaction, confirmedFeeSun: Long) {
        if (network.state.value.issue != null) return

        val state = _amlState.value
        val canPay = state == AmlUiState.Missing || state == AmlUiState.Failed ||
            (state is AmlUiState.Success && !state.renewing)
        if (!canPay || tx.receiverAddressId == null || confirmedFeeSun <= 0) return
        if (_amlFee.value != AmlFeeState.Ready(confirmedFeeSun)) return
        if (!_amlPaymentEvent.compareAndSet(AmlPaymentUiEvent.Idle, AmlPaymentUiEvent.Loading)) return

        viewModelScope.launch(ioDispatcher) {
            try {
                submitAmlPayment(tx, confirmedFeeSun)
            } catch (error: CancellationException) {
                throw error
            } catch (_: TronUnavailableException) {
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Сеть TRON недоступна")
            } catch (_: Exception) {
                _amlState.value = AmlUiState.Error("Проверьте статус отчёта перед новой оплатой.")
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Не удалось подтвердить результат оплаты")
            }
        }
    }

    private suspend fun submitAmlPayment(tx: Transaction, confirmedFeeSun: Long) {
        // Автопроверка могла начаться, пока пользователь читал подтверждение.
        if (pendingAmlTransactionLocalRepository.exists(tx.txId)) {
            showPendingReport()
            _amlPaymentEvent.value = AmlPaymentUiEvent.Idle
            return
        }

        val centralAddress = centralAddressLocalRepository.get()
        if (centralAddress == null) {
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Не найден центральный адрес кошелька")
            return
        }

        val serverConfig = configRepository.getFeeConfiguration().getOrElse {
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Сервер недоступен")
            return
        }

        if (serverConfig.amlFee != confirmedFeeSun) {
            _amlFee.value = if (serverConfig.amlFee > 0) AmlFeeState.Ready(serverConfig.amlFee) else AmlFeeState.Unavailable
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Стоимость изменилась", "Проверьте сумму и подтвердите оплату заново")
            return
        }

        val amount = confirmedFeeSun.toBigInteger()
        val balance = tron.addressUtilities.getTrxBalance(centralAddress.address)
        if (balance < amount) {
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error(
                title = "Недостаточно средств",
                message = "Необходимо ${amount.toTokenAmount().toPlainString()} TRX",
            )
            return
        }

        val userId = profileLocalRepository.getUserId()
        val trxFeeAddress = serverConfig.trxFeeAddress
        val privateKey = ByteUtils.parseHex(centralAddress.privateKey)

        try {
            val signedTxnBytes = tron.transactions.getSignedTrxTransaction(
                fromAddress = centralAddress.address,
                toAddress = trxFeeAddress,
                privateKey = privateKey,
                amount = amount,
            )
            val estimateBandwidth = tron.transactions.estimateBandwidth(
                fromAddress = centralAddress.address,
                toAddress = trxFeeAddress,
                privateKey = privateKey,
                amount = amount,
            )

            val txnBytes = signedTxnBytes.signedTxn?.toBase64()
            if (txnBytes == null) {
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error(
                    title = "Ошибка",
                    message = "Не удалось подписать транзакцию",
                )
                return
            }

            if (network.state.value.issue != null) {
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Нет связи. Платёж не отправлен.")
                return
            }

            processAmlPaymentUseCase(
                ProcessAmlPaymentUseCase.Params(
                    userId = userId,
                    txHash = tx.txId,
                    address = tx.receiverAddress,
                    paymentAddress = trxFeeAddress,
                    bandwidthRequired = estimateBandwidth.bandwidth,
                    txnBytes = txnBytes,
                ),
            ).fold(
                onSuccess = { result ->
                    if (result.status == PaymentStatus.FAILED) {
                        _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Платёж отклонён")
                        return@fold
                    }

                    pendingAmlTransactionLocalRepository.insert(PendingAmlTransactionLocal(txId = tx.txId))
                    showPendingReport()
                    _amlPaymentEvent.value = AmlPaymentUiEvent.Success("Пришлём уведомление, когда отчёт будет готов.")
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    if (error is NetworkError.TimeoutError || error is NetworkError.ConnectionError) {
                        pendingAmlTransactionLocalRepository.insert(PendingAmlTransactionLocal(txId = tx.txId))
                        showPendingReport()
                    }
                    _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", mapAmlErrorToMessage(error))
                },
            )
        } finally {
            privateKey.fill(0)
        }
    }

    private fun showPendingReport() {
        val previous = _amlState.value as? AmlUiState.Success
        _amlState.value = previous?.copy(renewing = true) ?: AmlUiState.Pending
    }

    fun resetAmlPaymentEvent() {
        _amlPaymentEvent.value = AmlPaymentUiEvent.Idle
    }

    fun downloadPdf(txId: String) {
        if (!_pdfDownloadEvent.compareAndSet(PdfDownloadUiEvent.Idle, PdfDownloadUiEvent.Loading)) return

        viewModelScope.launch(ioDispatcher) {
            val userId = try {
                profileLocalRepository.getUserId()
            } catch (_: NoSuchElementException) {
                _pdfDownloadEvent.value = PdfDownloadUiEvent.Error("Не удалось найти профиль кошелька")
                return@launch
            }

            _pdfDownloadEvent.value = downloadAmlPdfUseCase(userId, txId).fold(
                onSuccess = { PdfDownloadUiEvent.Success(it) },
                onFailure = {
                    if (it is CancellationException) throw it
                    PdfDownloadUiEvent.Error("Не удалось скачать PDF")
                },
            )
        }
    }

    fun resetPdfDownloadEvent() {
        _pdfDownloadEvent.value = PdfDownloadUiEvent.Idle
    }

    private fun mapAmlErrorToMessage(error: Throwable): String = when (error) {
        is AmlError.ReportNotFound -> "AML отчёт не найден"
        is AmlError.ProviderUnavailable -> "Сервис AML временно недоступен"
        is AmlError.RenewCooldownNotExpired -> "Обновление отчёта доступно раз в 24 часа"
        is AmlError.InvalidPaymentRequest -> "Некорректные данные платежа"
        is AmlError.ResourcePurchaseFailed -> "Не удалось приобрести ресурсы"
        is AmlError.InvalidTransaction -> "Некорректная транзакция"
        is NetworkError.TimeoutError, is NetworkError.ConnectionError -> "Уточните статус оплаты. Не повторяйте платёж."
        else -> "Не удалось выполнить запрос"
    }
}
