package com.profpay.feature.transfer.presentation.details.aml

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal
import com.profpay.domain.aml.repository.AmlRepository
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.DownloadAmlPdfUseCase
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.feature.transfer.authorization.WalletAmlAccess
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
internal class AmlDetailsViewModel @Inject constructor(
    private val getReport: GetAmlReportUseCase,
    private val payment: PayAmlReport,
    private val reports: AmlRepository,
    private val downloadReport: DownloadAmlPdfUseCase,
    private val pendingPayments: PendingAmlTransactionLocalRepository,
    private val network: NetworkMonitor,
    private val access: WalletAmlAccess,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val activeCard = MutableStateFlow<AmlCard?>(null)
    private val current = MutableStateFlow(AmlDetailsState())
    internal val state = current.asStateFlow()
    internal val sessions = access.sessions

    private val submitting = mutableSetOf<String>()
    private var reportJob: Job? = null
    private var reportUsesNetwork = false
    private var feeJob: Job? = null
    private var pdfJob: Job? = null

    init {
        viewModelScope.launch {
            sessions.collect {
                val shown = current.value.card ?: return@collect
                if (!shown.access.isCurrent()) close(shown)
            }
        }
    }

    internal fun open(transaction: AmlTransaction): AmlCard? {
        val request = access.begin(transaction.walletId) ?: return null

        cancelReads()
        val previous = state.value.takeIf { shown ->
            val card = shown.card
            card != null && card.transaction == transaction && card.access.isCurrent()
        }?.report
        val report = when (previous) {
            is AmlUiState.Success -> previous.copy(refreshing = false)
            is AmlUiState.Pending -> previous
            else -> AmlUiState.Loading
        }

        val card = AmlCard(transaction, request)
        val paymentState = if (transaction.hash in submitting) AmlPaymentUiEvent.Loading else AmlPaymentUiEvent.Idle
        activeCard.value = card
        current.value = AmlDetailsState(card = card, report = report, payment = paymentState)

        return card
    }

    internal fun close(card: AmlCard) {
        if (activeCard.compareAndSet(card, null)) cancelReads()

        current.update { ui ->
            if (ui.card !== card) ui
            else if (!card.access.isCurrent()) AmlDetailsState()
            else ui.copy(pdf = PdfDownloadUiEvent.Idle)
        }
    }

    override fun onCleared() {
        activeCard.value = null
        current.value = AmlDetailsState()
    }

    internal fun isCurrent(card: AmlCard): Boolean = activeCard.value === card && card.access.isCurrent()

    private suspend fun authorize(card: AmlCard): AmlRequestAuthorization =
        card.access.authorize { activeCard.value === card }

    private fun cancelReads() {
        reportJob?.cancel()
        feeJob?.cancel()
        pdfJob?.cancel()

        reportJob = null
        feeJob = null
        pdfJob = null
    }

    internal fun loadFee(card: AmlCard) {
        if (!isCurrent(card) || !state.value.report.canOrderAml || feeJob?.isActive == true) return
        if (network.state.value.issue != null) return

        update(card) { it.copy(fee = AmlFeeState.Loading) }
        feeJob = viewModelScope.launch {
            val quote = try {
                payment.quote(authorize(card))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }

            val fee = quote?.let { AmlFeeState.Ready(it) } ?: AmlFeeState.Unavailable
            update(card) {
                if (it.report.canOrderAml) it.copy(fee = fee) else it
            }
        }
    }

    internal fun loadReport(card: AmlCard, allowNetwork: Boolean = true): Job? {
        if (!isCurrent(card) || card.transaction.hash in submitting) return null
        val running = reportJob?.takeIf { it.isActive }
        if (running != null && (!allowNetwork || reportUsesNetwork)) return running

        running?.cancel()

        val previous = state.value.report
        val canShowProgress = previous !is AmlUiState.Pending && previous !is AmlUiState.Success
        if (allowNetwork && canShowProgress) {
            feeJob?.cancel()
            feeJob = null
            update(card) { it.copy(report = AmlUiState.Loading, fee = AmlFeeState.Loading) }
        }

        reportUsesNetwork = allowNetwork
        reportJob = viewModelScope.launch {
            readAndShowReport(card, allowNetwork, canShowProgress)
        }

        return reportJob
    }

    private suspend fun readAndShowReport(card: AmlCard, allowNetwork: Boolean, canShowProgress: Boolean) {
        try {
            val tx = card.transaction
            val paymentId = pendingPayments.blockingPayment(tx.hash, tx.address, tx.token)?.id
            if (paymentId != null && canShowProgress) {
                update(card) { it.copy(report = AmlUiState.Pending()) }
            }
            if (!allowNetwork) return

            val fetched = fetchReport(card)
            showReport(card, fetched)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: NoSuchElementException) {
            showReport(card, AmlUiState.Error("Не удалось найти профиль кошелька"))
        } catch (_: Exception) {
            showReport(card, AmlUiState.Error("Не удалось загрузить отчёт. Попробуйте ещё раз."))
        }
    }

    private suspend fun fetchReport(card: AmlCard): AmlUiState = withContext(io) {
        val tx = card.transaction
        val authorization = authorize(card)
        val attempt = pendingPayments.blockingPayment(tx.hash, tx.address, tx.token)
        val result = getReport(
            authorization.userId, tx.address, tx.hash, tx.token, authorization,
            attempt?.paymentTxId, attempt?.paymentExpiresAtMillis,
        )
        if (!authorization.isCurrent()) throw CancellationException("AML card is no longer active")

        result.fold(
            onSuccess = { report -> reconcileReport(tx, report, attempt) },
            onFailure = { error -> reportLoadFailure(error, paymentPending = attempt != null) },
        )
    }

    private suspend fun reconcileReport(
        tx: AmlTransaction,
        report: AmlReport,
        attempt: PendingAmlTransactionLocal?,
    ): AmlUiState {
        val next = report.toUiState()
        if (next is AmlUiState.Success) pendingPayments.markAsSuccessful(tx.hash, tx.address, tx.token)
        if (report.status != AmlStatus.ERROR || attempt == null) return next

        // Отклонение старой оплаты не разблокирует более новую попытку с неизвестным исходом.
        if (attempt.paymentTxId == null || attempt.paymentTxId != report.paymentTxId) {
            return AmlUiState.Pending(delayed = true)
        }

        attempt.id?.let { pendingPayments.markAsError(it) }

        return AmlUiState.Failed
    }

    private fun reportLoadFailure(error: Throwable, paymentPending: Boolean): AmlUiState = when (error) {
        is CancellationException -> throw error
        is AmlError.ReportNotFound -> if (paymentPending) AmlUiState.Pending(delayed = true) else AmlUiState.Missing
        is AmlError.ProviderUnavailable -> AmlUiState.Error("Сервис AML временно недоступен")
        else -> AmlUiState.Error("Не удалось загрузить отчёт. Попробуйте ещё раз.")
    }

    private fun showReport(card: AmlCard, fetched: AmlUiState) = update(card) { ui ->
        val previous = ui.report
        val report = when {
            fetched is AmlUiState.Error && previous is AmlUiState.Pending -> previous.copy(delayed = true)
            (fetched is AmlUiState.Error || fetched == AmlUiState.Missing) && previous is AmlUiState.Success ->
                previous.copy(refreshFailed = true)

            else -> fetched
        }

        ui.copy(report = report)
    }

    internal fun pay(card: AmlCard, quote: AmlPaymentQuote) {
        val ui = state.value

        if (!isCurrent(card) || network.state.value.issue != null || reportJob?.isActive == true) return
        if (!ui.report.canOrderAml || ui.fee != AmlFeeState.Ready(quote) || quote.totalSun <= 0) return
        if (ui.payment != AmlPaymentUiEvent.Idle || !submitting.add(card.transaction.hash)) return

        update(card) { it.copy(payment = AmlPaymentUiEvent.Loading) }
        viewModelScope.launch {
            try {
                val tx = card.transaction
                val authorization = authorize(card)
                val result = payment.pay(tx.address, tx.hash, tx.token, confirmedQuote = quote, authorization = authorization)
                showPayment(card, result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                update(card) { it.copy(payment = AmlPaymentUiEvent.Error("Оплата AML", "Не удалось завершить запрос")) }
            } finally {
                finishPayment(card)
            }
        }
    }

    private fun showPayment(card: AmlCard, outcome: AmlPaymentOutcome) {
        val refreshFee = outcome == AmlPaymentOutcome.PayerChanged ||
            outcome is AmlPaymentOutcome.Rejected && outcome.error == AmlError.QuoteChanged

        val event = when (outcome) {
            AmlPaymentOutcome.Accepted -> AmlPaymentUiEvent.Success("Статус обновится в карточке перевода.")
            AmlPaymentOutcome.Pending -> AmlPaymentUiEvent.Idle
            AmlPaymentOutcome.Unavailable ->
                AmlPaymentUiEvent.Error("Оплата AML", "Проверьте соединение и доступность Системного TRX.")

            AmlPaymentOutcome.PayerChanged ->
                AmlPaymentUiEvent.Error("Оплата AML", "Кошелёк изменился. Проверьте стоимость заново.")

            is AmlPaymentOutcome.InsufficientBalance -> AmlPaymentUiEvent.Error(
                title = "Недостаточно средств",
                message = "Необходимо ${outcome.requiredSun.toTokenAmount().toPlainString()} TRX",
            )

            is AmlPaymentOutcome.Rejected ->
                AmlPaymentUiEvent.Error("Оплата AML", outcome.error?.let(::errorMessage) ?: "Платёж отклонён")
        }

        update(card) { ui ->
            val report = when (outcome) {
                AmlPaymentOutcome.Accepted, AmlPaymentOutcome.Pending -> AmlUiState.Pending()
                else -> ui.report
            }

            ui.copy(report = report, payment = event)
        }
        if (refreshFee) loadFee(card)
    }

    private fun finishPayment(card: AmlCard) {
        submitting.remove(card.transaction.hash)
        val displayed = activeCard.value ?: return
        if (displayed.transaction.hash != card.transaction.hash) return

        update(displayed) { ui ->
            if (ui.payment == AmlPaymentUiEvent.Loading) ui.copy(payment = AmlPaymentUiEvent.Idle) else ui
        }

        // Повторно открытая карточка узнаёт исход из хранилища и API, по своему запросу.
        if (displayed !== card) {
            val issue = network.state.value.issue
            loadReport(displayed, allowNetwork = issue == null)
        }
    }

    internal fun renew(card: AmlCard) {
        if (!isCurrent(card) || reportJob?.isActive == true) return
        val previous = state.value.report as? AmlUiState.Success ?: return

        update(card) { it.copy(report = previous.copy(refreshing = true, refreshFailed = false)) }
        reportUsesNetwork = true
        reportJob = viewModelScope.launch {
            try {
                val tx = card.transaction
                val report = withContext(io) {
                    val authorization = authorize(card)
                    reports.renewAmlReport(tx.hash, tx.address, authorization.userId, tx.token, authorization)
                        .getOrThrow()
                        .toUiState()
                }
                val next = if (report is AmlUiState.Success) report else previous.copy(refreshFailed = true)
                update(card) { it.copy(report = next) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                update(card) {
                    it.copy(
                        report = previous.copy(refreshFailed = true),
                        payment = AmlPaymentUiEvent.Error("Обновление AML", errorMessage(error)),
                    )
                }
            }
        }
    }

    internal fun consumePayment(card: AmlCard, event: AmlPaymentUiEvent) = update(card) {
        if (it.payment === event) it.copy(payment = AmlPaymentUiEvent.Idle) else it
    }

    internal fun downloadPdf(card: AmlCard) {
        if (!isCurrent(card) || state.value.pdf != PdfDownloadUiEvent.Idle) return

        update(card) { it.copy(pdf = PdfDownloadUiEvent.Loading) }
        pdfJob = viewModelScope.launch {
            val event = try {
                withContext(io) {
                    val tx = card.transaction
                    val bytes = downloadReport(authorize(card), tx.hash, tx.address, tx.token).getOrThrow()
                    PdfDownloadUiEvent.Success(bytes)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: NoSuchElementException) {
                PdfDownloadUiEvent.Error("Не удалось найти профиль кошелька")
            } catch (_: Exception) {
                PdfDownloadUiEvent.Error("Не удалось скачать PDF")
            }

            update(card) { it.copy(pdf = event) }
        }
    }

    internal fun consumePdf(card: AmlCard, event: PdfDownloadUiEvent) = update(card) {
        if (it.pdf === event) it.copy(pdf = PdfDownloadUiEvent.Idle) else it
    }

    private inline fun update(card: AmlCard, change: (AmlDetailsState) -> AmlDetailsState) {
        current.update { if (isCurrent(card) && it.card === card) change(it) else it }
    }

    private fun errorMessage(error: Throwable): String = when (error) {
        is AmlError.ReportNotFound -> "Отчёт AML не найден"
        is AmlError.ProviderUnavailable -> "Сервис AML временно недоступен"
        AmlError.QuoteChanged -> "Стоимость изменилась. Проверьте сумму и подтвердите оплату заново."
        AmlError.ChainUnavailable -> "Сеть TRON недоступна"
        AmlError.BandwidthUnavailable -> "Ресурс Bandwidth недоступен. Оплата не отправлена."
        AmlError.PayerBusy -> "Системный TRX занят другой операцией. Попробуйте позже."
        AmlError.PaymentExpired -> "Истёк срок оплаты. Проверьте стоимость и попробуйте снова."
        AmlError.ResourceLimit -> "Лимит ресурсов исчерпан. Попробуйте позже."
        is AmlError.RenewCooldownNotExpired -> "Обновление отчёта доступно раз в 24 часа"
        is AmlError.InvalidPaymentRequest -> "Некорректные данные платежа"
        is AmlError.ResourcePurchaseFailed -> "Не удалось приобрести ресурсы"
        is AmlError.InvalidTransaction -> "Некорректная транзакция"
        is NetworkError.TimeoutError, is NetworkError.ConnectionError -> "Уточните статус оплаты. Не повторяйте платёж."
        else -> "Не удалось выполнить запрос"
    }
}
