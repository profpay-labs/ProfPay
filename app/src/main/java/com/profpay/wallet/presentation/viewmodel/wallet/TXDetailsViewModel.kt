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
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.model.PaymentStatus
import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.DownloadAmlPdfUseCase
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.aml.repository.AmlRepository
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
    private val amlRepository: AmlRepository,
    private val downloadAmlPdfUseCase: DownloadAmlPdfUseCase,
    private val walletProfileLocalRepository: WalletProfileLocalRepository,
    private val profileLocalRepository: ProfileLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tron: Tron,
    private val centralAddressLocalRepository: CentralAddressLocalRepository,
    private val pendingAmlTransactionLocalRepository: PendingAmlTransactionLocalRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val network: NetworkMonitor,
) : ViewModel() {

    private var reportJob: Job? = null
    private var feeJob: Job? = null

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

    fun loadAmlFee() {
        if (feeJob?.isActive == true) return

        feeJob = viewModelScope.launch(ioDispatcher) {
            _amlFee.value = AmlFeeState.Loading

            val quote = try {
                val centralAddress = centralAddressLocalRepository.get()
                centralAddress?.let { amlRepository.quoteAmlPayment(it.address).getOrThrow() }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }

            _amlFee.value = quote?.let { AmlFeeState.Ready(it) } ?: AmlFeeState.Unavailable
        }
    }

    fun loadAmlReport(tx: Transaction): Job? {
        if (_amlPaymentEvent.value == AmlPaymentUiEvent.Loading || reportJob?.isActive == true) return null

        val previous = _amlState.value
        if (previous !is AmlUiState.Pending && previous !is AmlUiState.Success) {
            _amlState.value = AmlUiState.Loading
        }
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

            val next = result.fold(
                onSuccess = { report ->
                    val reportState = report.toUiState()
                    if (reportState is AmlUiState.Success) {
                        pendingAmlTransactionLocalRepository.markAsSuccessful(tx.txId)
                    } else if (report.status == AmlStatus.ERROR) {
                        pendingAmlTransactionLocalRepository.markAsError(tx.txId)
                    }

                    reportState
                },
                onFailure = { error ->
                    when (error) {
                        is CancellationException -> throw error
                        is AmlError.ReportNotFound -> if (pendingAmlTransactionLocalRepository.exists(tx.txId)) {
                            AmlUiState.Pending()
                        } else {
                            AmlUiState.Missing
                        }
                        is AmlError.ProviderUnavailable -> AmlUiState.Error("Сервис AML временно недоступен")
                        else -> AmlUiState.Error("Не удалось загрузить отчёт. Попробуйте ещё раз.")
                    }
                },
            )

            _amlState.value = when {
                next is AmlUiState.Error && previous is AmlUiState.Success -> previous.copy(refreshFailed = true)
                next is AmlUiState.Error && previous is AmlUiState.Pending -> previous.copy(delayed = true)
                else -> next
            }
        }

        return reportJob
    }

    fun processAmlPayment(tx: Transaction, quote: AmlPaymentQuote) {
        if (network.state.value.issue != null) return

        val state = _amlState.value
        if (state != AmlUiState.Missing && state != AmlUiState.Failed) return
        if (tx.receiverAddressId == null || quote.totalSun <= 0) return
        if (_amlFee.value != AmlFeeState.Ready(quote)) return
        if (!_amlPaymentEvent.compareAndSet(AmlPaymentUiEvent.Idle, AmlPaymentUiEvent.Loading)) return

        viewModelScope.launch(ioDispatcher) {
            try {
                submitAmlPayment(tx, quote)
            } catch (error: CancellationException) {
                throw error
            } catch (_: TronUnavailableException) {
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Сеть TRON недоступна")
            } catch (_: Exception) {
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Не удалось завершить запрос")
            }
        }
    }

    private suspend fun submitAmlPayment(tx: Transaction, quote: AmlPaymentQuote) {
        // Автопроверка могла начаться, пока пользователь читал подтверждение.
        if (pendingAmlTransactionLocalRepository.exists(tx.txId)) {
            _amlState.value = AmlUiState.Pending()
            _amlPaymentEvent.value = AmlPaymentUiEvent.Idle
            return
        }

        val centralAddress = centralAddressLocalRepository.get()
        if (centralAddress == null) {
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Не найден центральный адрес кошелька")
            return
        }

        if (centralAddress.address != quote.payerAddress) {
            loadAmlFee()
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Кошелёк изменился. Проверьте стоимость заново.")
            return
        }

        val amount = quote.totalSun.toBigInteger()
        val balance = tron.addressUtilities.getTrxBalance(centralAddress.address)
        if (balance < amount) {
            _amlPaymentEvent.value = AmlPaymentUiEvent.Error(
                title = "Недостаточно средств",
                message = "Необходимо ${amount.toTokenAmount().toPlainString()} TRX",
            )
            return
        }

        val userId = profileLocalRepository.getUserId()
        val trxFeeAddress = quote.paymentAddress
        val privateKey = ByteUtils.parseHex(centralAddress.privateKey)

        try {
            val signedTxnBytes = tron.transactions.getSignedTrxTransaction(
                fromAddress = centralAddress.address,
                toAddress = trxFeeAddress,
                privateKey = privateKey,
                amount = amount,
            )
            val estimateBandwidth = tron.transactions.estimateBandwidthTrx(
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
                    tokenName = tx.tokenName,
                    quotedServiceFeeSun = quote.serviceFeeSun,
                ),
            ).fold(
                onSuccess = { result ->
                    if (result.status == PaymentStatus.FAILED) {
                        _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", "Платёж отклонён")
                        return@fold
                    }

                    pendingAmlTransactionLocalRepository.insert(PendingAmlTransactionLocal(txId = tx.txId))
                    _amlState.value = AmlUiState.Pending()
                    _amlPaymentEvent.value = AmlPaymentUiEvent.Success("Статус обновится в карточке перевода.")
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    if (error == AmlError.QuoteChanged) loadAmlFee()

                    if (error is AmlError.PaymentPending || error is AmlError.ReportAlreadyExists ||
                        error is NetworkError.TimeoutError || error is NetworkError.ConnectionError ||
                        error is NetworkError.ParseError || error is AmlError.ResourcePurchaseFailed
                    ) {
                        pendingAmlTransactionLocalRepository.insert(PendingAmlTransactionLocal(txId = tx.txId))
                        _amlState.value = AmlUiState.Pending()
                        _amlPaymentEvent.value = AmlPaymentUiEvent.Idle
                    } else {
                        _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Оплата AML", mapAmlErrorToMessage(error))
                    }
                },
            )
        } finally {
            privateKey.fill(0)
        }
    }

    fun renewAmlReport(tx: Transaction) {
        val previous = _amlState.value as? AmlUiState.Success ?: return
        if (previous.refreshing || reportJob?.isActive == true) return

        _amlState.value = previous.copy(refreshing = true, refreshFailed = false)
        reportJob = viewModelScope.launch(ioDispatcher) {
            try {
                val userId = profileLocalRepository.getUserId()
                val report = amlRepository.renewAmlReport(tx.txId, tx.receiverAddress, userId, tx.tokenName)
                    .getOrThrow()
                val next = report.toUiState()

                _amlState.value = if (next is AmlUiState.Success) next else previous.copy(refreshFailed = true)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _amlState.value = previous.copy(refreshFailed = true)
                _amlPaymentEvent.value = AmlPaymentUiEvent.Error("Обновление AML", mapAmlErrorToMessage(error))
            }
        }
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
        AmlError.QuoteChanged -> "Стоимость изменилась. Проверьте сумму и подтвердите оплату заново."
        AmlError.BandwidthUnavailable -> "Ресурс Bandwidth недоступен. Оплата не отправлена."
        is AmlError.RenewCooldownNotExpired -> "Обновление отчёта доступно раз в 24 часа"
        is AmlError.InvalidPaymentRequest -> "Некорректные данные платежа"
        is AmlError.ResourcePurchaseFailed -> "Не удалось приобрести ресурсы"
        is AmlError.InvalidTransaction -> "Некорректная транзакция"
        is NetworkError.TimeoutError, is NetworkError.ConnectionError -> "Уточните статус оплаты. Не повторяйте платёж."
        else -> "Не удалось выполнить запрос"
    }
}
