package com.profpay.wallet.presentation.viewmodel.wallet.aml

import androidx.lifecycle.viewModelScope
import com.google.protobuf.ByteString
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.Tron
import com.profpay.core.tron.model.BandwidthEstimate
import com.profpay.core.tron.model.SignedTransactionData
import com.profpay.data.aml.service.AmlPaymentProcessor
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.repository.AmlRepository
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.DownloadAmlPdfUseCase
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.presentation.ui.screens.wallet.AMLType
import com.profpay.wallet.presentation.ui.screens.wallet.aml.toAmlType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class TXDetailsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val connection = MutableStateFlow(ConnectionState())
    private val reports = mockk<AmlRepository>()
    private val tron = mockk<Tron>()
    private val profiles = mockk<ProfileLocalRepository>()
    private val pending = mockk<PendingAmlTransactionLocalRepository>()
    private val central = mockk<CentralAddressLocalRepository>()
    private val quote = AmlPaymentQuote(1_000_000, 909_375, 1_909_375, "collector", "central")

    private val tx = AmlTransaction(id = 1, walletId = 3, hash = "transfer", address = "receiver", token = "TRX")
    private val other = tx.copy(id = 2, hash = "another-transfer", address = "another-receiver")
    private val lock = AppLockManager(mockk())
    private val models = mutableListOf<AmlDetailsViewModel>()
    private val network = mockk<NetworkMonitor> { every { state } returns connection }
    private val report = AmlReport(1, "report", 0.0, AmlStatus.SUCCESS, emptyList(), 1L)
    private lateinit var model: AmlDetailsViewModel
    private lateinit var card: AmlCard
    private lateinit var payments: AmlPaymentProcessor

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { profiles.getUserId() } returns 1L
        coEvery { pending.exists(tx.hash) } returns false
        coEvery { pending.markAsSuccessful(tx.hash) } returns Unit
        coEvery { pending.markAsError(tx.hash) } returns Unit
        coEvery { pending.insert(any()) } returns 1L
        coEvery { central.get() } returns mockk<CentralAddressLocal> { every { address } returns "central" }
        coEvery { reports.quoteAmlPayment("central") } returns Result.success(quote)
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token) } returns
            Result.failure(AmlError.ReportNotFound(tx.hash))

        coEvery { pending.exists(other.hash) } returns false
        coEvery { reports.getAmlReport(other.hash, other.address, 1L, other.token) } returns
            Result.failure(AmlError.ReportNotFound(other.hash))

        lock.unlock()
        payments = AmlPaymentProcessor(
            centralAddressLocalRepository = central,
            pending = pending,
            tron = tron,
            profiles = profiles,
            reports = reports,
            submitPayment = ProcessAmlPaymentUseCase(reports),
            network = network,
            auth = mockk { every { getWalletAddress() } returns "root" },
            ioDispatcher = dispatcher,
        )

        model = newModel(payments)
        card = model.open(tx)
    }

    private fun newModel(payment: PayAmlReport) = AmlDetailsViewModel(
        getReport = GetAmlReportUseCase(reports),
        payment = payment,
        reports = reports,
        downloadReport = DownloadAmlPdfUseCase(reports),
        profiles = profiles,
        pendingPayments = pending,
        network = network,
        lock = lock,
        io = dispatcher,
    ).also(models::add)

    @AfterEach
    fun tearDown() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    @Test
    fun lostConnectionBetweenQuoteAndPaymentCannotStartOrReplayBilling() = runTest(dispatcher) {
        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()

        connection.value = ConnectionState(internet = false)
        model.pay(card, quote)
        advanceUntilIdle()
        connection.value = ConnectionState()
        advanceUntilIdle()

        assertEquals(AmlPaymentUiEvent.Idle, model.state.value.payment)
        coVerify(exactly = 1) { central.get() }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun priceChangeRequiresNewConfirmationEvenAfterTwoTaps() = runTest(dispatcher) {
        val updated = quote.copy(bandwidthFeeSun = 920_000, totalSun = 1_920_000)
        coEvery { reports.quoteAmlPayment("central") } returnsMany listOf(Result.success(quote), Result.success(updated))
        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()

        model.loadFee(card)
        advanceUntilIdle()

        repeat(2) { model.pay(card, quote) }
        advanceUntilIdle()

        assertEquals(AmlFeeState.Ready(updated), model.state.value.fee)
        assertEquals(AmlPaymentUiEvent.Idle, model.state.value.payment)
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun signsTheTotalAndReloadsTheQuoteWhenTheServerRejectsIt() = runTest(dispatcher) {
        val updated = quote.copy(bandwidthFeeSun = 920_000, totalSun = 1_920_000)
        val amount = quote.totalSun.toBigInteger()
        coEvery { central.get() } returns mockk<CentralAddressLocal> {
            every { address } returns "central"
            every { privateKey } returns "00"
        }
        every { tron.addressUtilities } returns mockk {
            every { getTrxBalance("central") } returns 10_000_000L.toBigInteger()
        }
        every { tron.transactions } returns mockk {
            every { getSignedTrxTransaction("central", "collector", any(), amount) } returns
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), 0)
            every { estimateBandwidthTrx("central", "collector", any(), amount) } returns BandwidthEstimate(267)
        }
        coEvery { reports.quoteAmlPayment("central") } returnsMany listOf(Result.success(quote), Result.success(updated))
        coEvery {
            reports.createAmlPayment(
                1L, tx.hash, tx.address, quote.paymentAddress, 267, any(), tx.token, quote.serviceFeeSun, any(),
            )
        } returns Result.failure(AmlError.QuoteChanged)

        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()
        model.pay(card, quote)
        advanceUntilIdle()

        assertEquals(AmlFeeState.Ready(updated), model.state.value.fee)
        assertInstanceOf(AmlPaymentUiEvent.Error::class.java, model.state.value.payment)
        assertEquals(AmlUiState.Missing, model.state.value.report)
        coVerify(exactly = 1) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun pendingPaymentStartedDuringConfirmationBlocksManualPayment() = runTest(dispatcher) {
        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()

        coEvery { pending.exists(tx.hash) } returns true
        model.pay(card, quote)
        advanceUntilIdle()
        assertEquals(AmlUiState.Pending(), model.state.value.report)
        assertEquals(AmlPaymentUiEvent.Idle, model.state.value.payment)
        coVerify(exactly = 1) { central.get() }
    }

    @Test
    fun autoAndManualUseOneQuotedPaymentAndDoNotResubmitAfterLostResponse() = runTest(dispatcher) {
        val amount = quote.totalSun.toBigInteger()
        var saved = false
        coEvery { pending.exists(tx.hash) } answers { saved }
        coEvery { pending.insert(any()) } answers {
            saved = true
            1L
        }
        coEvery { central.get() } returns mockk<CentralAddressLocal> {
            every { address } returns "central"
            every { privateKey } returns "00"
        }
        every { tron.addressUtilities } returns mockk {
            every { getTrxBalance("central") } returns 10_000_000L.toBigInteger()
        }
        every { tron.transactions } returns mockk {
            every { getSignedTrxTransaction("central", "collector", any(), amount) } returns
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), 0)
            every { estimateBandwidthTrx("central", "collector", any(), amount) } returns BandwidthEstimate(267)
        }
        coEvery {
            reports.createAmlPayment(
                1L, tx.hash, tx.address, quote.paymentAddress, 267, any(), tx.token, quote.serviceFeeSun, any(),
            )
        } answers {
            check(saved)
            Result.failure(NetworkError.TimeoutError(IOException()))
        }

        val auto = async { payments.pay(tx.address, tx.hash, tx.token) }
        val manual = async { payments.pay(tx.address, tx.hash, tx.token, confirmedQuote = quote) }
        assertEquals(AmlPaymentOutcome.Pending, auto.await())
        assertEquals(AmlPaymentOutcome.Pending, manual.await())
        coVerify(exactly = 1) { reports.quoteAmlPayment("central") }
        coVerify(exactly = 1) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { pending.markAsError(tx.hash) }
    }

    @Test
    fun reportArrivesWithoutPushAndClearsLocalPayment() = runTest(dispatcher) {
        coEvery { pending.exists(tx.hash) } returns true
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token) } returnsMany listOf(
            Result.success(report.copy(amlId = "", status = AmlStatus.PENDING)),
            Result.success(report),
        )

        model.loadReport(card)?.join()
        assertEquals(AmlUiState.Pending(), model.state.value.report)

        model.loadReport(card)?.join()
        assertEquals(AmlUiState.Success(report), model.state.value.report)
        coVerify(exactly = 1) { pending.markAsSuccessful(tx.hash) }
    }

    @Test
    fun failedRenewalKeepsPdfAvailableAndNeverCreatesPayment() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token) } returns Result.success(report)
        coEvery { reports.renewAmlReport(tx.hash, tx.address, 1L, tx.token) } returns
            Result.failure(AmlError.ProviderUnavailable())

        model.loadReport(card)?.join()
        model.renew(card)
        advanceUntilIdle()

        assertEquals(AmlUiState.Success(report, refreshFailed = true), model.state.value.report)
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun providerOutageCannotBeMistakenForMissingReport() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(any(), any(), any(), any()) } returns Result.failure(AmlError.ProviderUnavailable())
        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()

        assertInstanceOf(AmlUiState.Error::class.java, model.state.value.report)
        model.pay(card, quote)
        advanceUntilIdle()
        coVerify(exactly = 0) { central.get() }
    }

    @Test
    fun missingProfileDoesNotEnableBillingOrPdfDownload() = runTest(dispatcher) {
        coEvery { profiles.getUserId() } throws NoSuchElementException()
        model.loadReport(card)
        model.downloadPdf(card)
        advanceUntilIdle()

        assertInstanceOf(AmlUiState.Error::class.java, model.state.value.report)
        assertInstanceOf(PdfDownloadUiEvent.Error::class.java, model.state.value.pdf)
        coVerify(exactly = 0) { reports.downloadAmlPdf(any(), any()) }
    }

    @Test
    fun repeatedDownloadUsesOneRequest() = runTest(dispatcher) {
        val bytes = byteArrayOf(1, 2, 3)
        coEvery { reports.downloadAmlPdf(1L, tx.hash) } returns Result.success(bytes)

        repeat(2) { model.downloadPdf(card) }
        advanceUntilIdle()
        assertEquals(PdfDownloadUiEvent.Success(bytes), model.state.value.pdf)
        coVerify(exactly = 1) { reports.downloadAmlPdf(1L, tx.hash) }
    }

    @Test
    fun reopenedCardRestoresPaymentBeforeNetworkAndKeepsItDuringProviderOutage() = runTest(dispatcher) {
        model.close(card)
        val reopened = newModel(payments)
        val reopenedCard = reopened.open(tx)
        coEvery { pending.exists(tx.hash) } returns true

        reopened.loadReport(reopenedCard, allowNetwork = false)?.join()
        assertEquals(AmlUiState.Pending(), reopened.state.value.report)
        coVerify(exactly = 0) { reports.getAmlReport(any(), any(), any(), any()) }

        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token) } returns
            Result.failure(AmlError.ProviderUnavailable())
        reopened.loadReport(reopenedCard)?.join()
        assertEquals(AmlUiState.Pending(delayed = true), reopened.state.value.report)

        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token) } returns Result.success(report)
        reopened.loadReport(reopenedCard)?.join()

        assertEquals(AmlUiState.Success(report), reopened.state.value.report)
        coVerify(exactly = 1) { pending.markAsSuccessful(tx.hash) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun oldConfirmationCannotPayAnotherCardEvenWhenTheirQuotesMatch() = runTest(dispatcher) {
        model.loadReport(card)?.join()
        model.loadFee(card)
        runCurrent()
        assertEquals(AmlFeeState.Ready(quote), model.state.value.fee)

        val nextCard = model.open(other)
        model.loadReport(nextCard)?.join()
        model.loadFee(nextCard)
        runCurrent()
        model.pay(card, quote)
        runCurrent()

        assertEquals(AmlFeeState.Ready(quote), model.state.value.fee)
        assertEquals(AmlPaymentUiEvent.Idle, model.state.value.payment)
        coVerify(exactly = 0) { pending.insert(any()) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun navigationDuringPaymentPreparationStopsBeforeCreatingThePayment() = runTest(dispatcher) {
        val amount = quote.totalSun.toBigInteger()
        val payer = mockk<CentralAddressLocal> {
            every { address } returns "central"
            every { privateKey } returns "00"
        }
        val checkStarted = CompletableDeferred<Unit>()
        val startSubmission = CompletableDeferred<Unit>()
        var payerReads = 0
        coEvery { central.get() } coAnswers {
            if (++payerReads == 3) {
                checkStarted.complete(Unit)
                startSubmission.await()
            }

            payer
        }
        every { tron.addressUtilities } returns mockk {
            every { getTrxBalance("central") } returns 10_000_000L.toBigInteger()
        }
        every { tron.transactions } returns mockk {
            every { getSignedTrxTransaction("central", "collector", any(), amount) } returns
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), 0)
            every { estimateBandwidthTrx("central", "collector", any(), amount) } returns BandwidthEstimate(267)
        }

        model.loadReport(card)?.join()
        model.loadFee(card)
        runCurrent()
        model.pay(card, quote)
        checkStarted.await()

        val nextCard = model.open(other)
        startSubmission.complete(Unit)
        advanceUntilIdle()

        assertEquals(nextCard, model.state.value.card)
        assertEquals(AmlPaymentUiEvent.Idle, model.state.value.payment)
        coVerify(exactly = 0) { pending.insert(any()) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun lateReportAndPdfCannotAppearOnTheOpenCard() = runTest(dispatcher) {
        val reportResult = CompletableDeferred<Result<AmlReport>>()
        val pdfResult = CompletableDeferred<Result<ByteArray>>()
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token) } coAnswers {
            withContext(NonCancellable) { reportResult.await() }
        }
        coEvery { reports.downloadAmlPdf(1L, tx.hash) } coAnswers {
            withContext(NonCancellable) { pdfResult.await() }
        }
        val otherReport = report.copy(amlId = "other-report")
        coEvery { reports.getAmlReport(other.hash, other.address, 1L, other.token) } returns Result.success(otherReport)
        coEvery { pending.markAsSuccessful(other.hash) } returns Unit

        model.loadReport(card)
        model.downloadPdf(card)
        runCurrent()
        val nextCard = model.open(other)
        model.loadReport(nextCard)?.join()

        reportResult.complete(Result.success(report))
        pdfResult.complete(Result.success(byteArrayOf(1, 2, 3)))
        advanceUntilIdle()

        assertEquals(nextCard, model.state.value.card)
        assertEquals(AmlUiState.Success(otherReport), model.state.value.report)
        assertEquals(PdfDownloadUiEvent.Idle, model.state.value.pdf)
        coVerify(exactly = 0) { pending.markAsSuccessful(tx.hash) }
    }

    @Test
    fun lateQuoteCannotReplaceTheNextCardsPrice() = runTest(dispatcher) {
        val firstQuote = CompletableDeferred<Result<AmlPaymentQuote>>()
        val newQuote = quote.copy(bandwidthFeeSun = 920_000, totalSun = 1_920_000)
        var quotes = 0
        coEvery { reports.quoteAmlPayment("central") } coAnswers {
            if (++quotes == 1) withContext(NonCancellable) { firstQuote.await() } else Result.success(newQuote)
        }

        model.loadReport(card)?.join()
        model.loadFee(card)
        runCurrent()

        val nextCard = model.open(other)
        model.loadReport(nextCard)?.join()
        model.loadFee(nextCard)
        runCurrent()
        firstQuote.complete(Result.success(quote))
        advanceUntilIdle()

        assertEquals(AmlFeeState.Ready(newQuote), model.state.value.fee)
    }

    @Test
    fun resultOfSubmittedPaymentIsReconciledOnlyWhenOpeningItsTransfer() = runTest(dispatcher) {
        val result = CompletableDeferred<AmlPaymentOutcome>()
        val payment = mockk<PayAmlReport>()
        coEvery { payment.quote() } returns quote
        coEvery { payment.pay(tx.address, tx.hash, tx.token, quote, null, any()) } coAnswers {
            coEvery { pending.exists(tx.hash) } returns true
            result.await()
        }
        val details = newModel(payment)
        val original = details.open(tx)
        details.loadReport(original)?.join()
        details.loadFee(original)
        runCurrent()
        details.pay(original, quote)
        runCurrent()

        val different = details.open(other)
        details.loadReport(different)?.join()
        result.complete(AmlPaymentOutcome.Accepted)
        advanceUntilIdle()
        assertEquals(AmlUiState.Missing, details.state.value.report)
        assertEquals(AmlPaymentUiEvent.Idle, details.state.value.payment)

        val reopened = details.open(tx)
        details.loadReport(reopened)?.join()

        assertEquals(AmlUiState.Pending(), details.state.value.report)
        coVerify(exactly = 1) { payment.pay(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun reportStatusTakesPrecedenceOverNumericRisk() {
        assertEquals(AmlUiState.Pending(delayed = true), report.copy(status = AmlStatus.PENDING, delayed = true).toUiState())
        assertEquals(AmlUiState.Failed, report.copy(status = AmlStatus.ERROR).toUiState())
        assertInstanceOf(AmlUiState.Error::class.java, report.copy(amlId = "").toUiState())
        assertInstanceOf(AmlUiState.Error::class.java, report.copy(riskScore = Double.NaN).toUiState())
        assertEquals(AmlUiState.Success(report), report.toUiState())
    }

    @Test
    fun riskThresholdsMatchExistingWallet() {
        assertEquals(AMLType.LOW_RISC, report.copy(riskScore = 49.99).toAmlType())
        assertEquals(AMLType.MEDIUM_RISC, report.copy(riskScore = 50.0).toAmlType())
        assertEquals(AMLType.MEDIUM_RISC, report.copy(riskScore = 69.99).toAmlType())
        assertEquals(AMLType.HIGH_RISC, report.copy(riskScore = 70.0).toAmlType())
    }
}
