package com.profpay.wallet.presentation.viewmodel.wallet

import com.google.protobuf.ByteString
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.network.monitor.NetworkMonitor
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
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.presentation.ui.screens.wallet.AMLType
import com.profpay.wallet.presentation.ui.screens.wallet.aml.toAmlType
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlFeeState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlPaymentUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.AmlUiState
import com.profpay.wallet.presentation.viewmodel.wallet.aml.PdfDownloadUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.aml.toUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.math.BigInteger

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

    private val tx = Transaction(
        id = 1,
        txId = "transfer",
        senderAddressId = null,
        receiverAddressId = 2,
        senderAddress = "sender",
        receiverAddress = "receiver",
        walletId = 3,
        tokenName = "TRX",
        amount = BigInteger.ONE,
        timestamp = 1L,
        status = "CONFIRMED",
        isProcessed = true,
        type = TransactionType.RECEIVE,
        statusCode = TransactionStatusCode.SUCCESS,
        commission = BigInteger.ZERO,
    )
    private val report = AmlReport(1, "report", 0.0, AmlStatus.SUCCESS, emptyList(), 1L)
    private lateinit var model: TXDetailsViewModel
    private lateinit var payments: AmlPaymentProcessor

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { profiles.getUserId() } returns 1L
        coEvery { pending.exists(tx.txId) } returns false
        coEvery { pending.markAsSuccessful(tx.txId) } returns Unit
        coEvery { pending.markAsError(tx.txId) } returns Unit
        coEvery { pending.insert(any()) } returns 1L
        coEvery { central.get() } returns mockk<CentralAddressLocal> { every { address } returns "central" }
        coEvery { reports.quoteAmlPayment("central") } returns Result.success(quote)
        coEvery { reports.getAmlReport(tx.txId, tx.receiverAddress, 1L, tx.tokenName) } returns
            Result.failure(AmlError.ReportNotFound(tx.txId))

        val network = mockk<NetworkMonitor> { every { state } returns connection }
        payments = AmlPaymentProcessor(
            centralAddressLocalRepository = central,
            pending = pending,
            tron = tron,
            profiles = profiles,
            reports = reports,
            submitPayment = ProcessAmlPaymentUseCase(reports),
            network = network,
            ioDispatcher = dispatcher,
        )

        model = TXDetailsViewModel(
            getAmlReportUseCase = GetAmlReportUseCase(reports),
            payment = payments,
            amlRepository = reports,
            downloadAmlPdfUseCase = DownloadAmlPdfUseCase(reports),
            profileLocalRepository = profiles,
            walletProfileLocalRepository = mockk(),
            transactionLocalRepository = mockk(),
            exchangeRatesLocalRepository = mockk(),
            pendingAmlTransactionLocalRepository = pending,
            ioDispatcher = dispatcher,
            network = network,
        )
    }

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun lostConnectionBetweenQuoteAndPaymentCannotStartOrReplayBilling() = runTest(dispatcher) {
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()

        connection.value = ConnectionState(internet = false)
        model.processAmlPayment(tx, quote)
        advanceUntilIdle()
        connection.value = ConnectionState()
        advanceUntilIdle()

        assertEquals(AmlPaymentUiEvent.Idle, model.amlPaymentEvent.value)
        coVerify(exactly = 1) { central.get() }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun priceChangeRequiresNewConfirmationEvenAfterTwoTaps() = runTest(dispatcher) {
        val updated = quote.copy(bandwidthFeeSun = 920_000, totalSun = 1_920_000)
        coEvery { reports.quoteAmlPayment("central") } returnsMany listOf(Result.success(quote), Result.success(updated))
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()

        model.loadAmlFee()
        advanceUntilIdle()

        repeat(2) { model.processAmlPayment(tx, quote) }
        advanceUntilIdle()

        assertEquals(AmlFeeState.Ready(updated), model.amlFee.value)
        assertEquals(AmlPaymentUiEvent.Idle, model.amlPaymentEvent.value)
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any()) }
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
                1L, tx.txId, tx.receiverAddress, quote.paymentAddress, 267, any(), tx.tokenName, quote.serviceFeeSun,
            )
        } returns Result.failure(AmlError.QuoteChanged)

        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()
        model.processAmlPayment(tx, quote)
        advanceUntilIdle()

        assertEquals(AmlFeeState.Ready(updated), model.amlFee.value)
        assertInstanceOf(AmlPaymentUiEvent.Error::class.java, model.amlPaymentEvent.value)
        assertEquals(AmlUiState.Missing, model.amlState.value)
        coVerify(exactly = 1) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun pendingPaymentStartedDuringConfirmationBlocksManualPayment() = runTest(dispatcher) {
        coEvery { pending.exists(tx.txId) } returnsMany listOf(false, true)
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()

        model.processAmlPayment(tx, quote)
        advanceUntilIdle()
        assertEquals(AmlUiState.Pending(), model.amlState.value)
        assertEquals(AmlPaymentUiEvent.Idle, model.amlPaymentEvent.value)
        coVerify(exactly = 1) { central.get() }
    }

    @Test
    fun autoAndManualUseOneQuotedPaymentAndDoNotResubmitAfterLostResponse() = runTest(dispatcher) {
        val amount = quote.totalSun.toBigInteger()
        var saved = false
        coEvery { pending.exists(tx.txId) } answers { saved }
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
                1L, tx.txId, tx.receiverAddress, quote.paymentAddress, 267, any(), tx.tokenName, quote.serviceFeeSun,
            )
        } answers {
            check(saved)
            Result.failure(NetworkError.TimeoutError(IOException()))
        }

        val auto = async { payments.pay(tx.receiverAddress, tx.txId, tx.tokenName) }
        val manual = async { payments.pay(tx.receiverAddress, tx.txId, tx.tokenName, confirmedQuote = quote) }
        assertEquals(AmlPaymentOutcome.Pending, auto.await())
        assertEquals(AmlPaymentOutcome.Pending, manual.await())
        coVerify(exactly = 1) { reports.quoteAmlPayment("central") }
        coVerify(exactly = 1) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { pending.markAsError(tx.txId) }
    }

    @Test
    fun reportArrivesWithoutPushAndClearsLocalPayment() = runTest(dispatcher) {
        coEvery { pending.exists(tx.txId) } returns true
        coEvery { reports.getAmlReport(tx.txId, tx.receiverAddress, 1L, tx.tokenName) } returnsMany listOf(
            Result.success(report.copy(amlId = "", status = AmlStatus.PENDING)),
            Result.success(report),
        )

        model.loadAmlReport(tx)?.join()
        assertEquals(AmlUiState.Pending(), model.amlState.value)

        model.loadAmlReport(tx)?.join()
        assertEquals(AmlUiState.Success(report), model.amlState.value)
        coVerify(exactly = 1) { pending.markAsSuccessful(tx.txId) }
    }

    @Test
    fun failedRenewalKeepsPdfAvailableAndNeverCreatesPayment() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(tx.txId, tx.receiverAddress, 1L, tx.tokenName) } returns Result.success(report)
        coEvery { reports.renewAmlReport(tx.txId, tx.receiverAddress, 1L, tx.tokenName) } returns
            Result.failure(AmlError.ProviderUnavailable())

        model.loadAmlReport(tx)?.join()
        model.renewAmlReport(tx)
        advanceUntilIdle()

        assertEquals(AmlUiState.Success(report, refreshFailed = true), model.amlState.value)
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun providerOutageCannotBeMistakenForMissingReport() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(any(), any(), any(), any()) } returns Result.failure(AmlError.ProviderUnavailable())
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()

        assertInstanceOf(AmlUiState.Error::class.java, model.amlState.value)
        model.processAmlPayment(tx, quote)
        advanceUntilIdle()
        coVerify(exactly = 1) { central.get() }
    }

    @Test
    fun missingProfileDoesNotEnableBillingOrPdfDownload() = runTest(dispatcher) {
        coEvery { profiles.getUserId() } throws NoSuchElementException()
        model.loadAmlReport(tx)
        model.downloadPdf(tx.txId)
        advanceUntilIdle()

        assertInstanceOf(AmlUiState.Error::class.java, model.amlState.value)
        assertInstanceOf(PdfDownloadUiEvent.Error::class.java, model.pdfDownloadEvent.value)
        coVerify(exactly = 0) { reports.downloadAmlPdf(any(), any()) }
    }

    @Test
    fun repeatedDownloadUsesOneRequest() = runTest(dispatcher) {
        val bytes = byteArrayOf(1, 2, 3)
        coEvery { reports.downloadAmlPdf(1L, tx.txId) } returns Result.success(bytes)

        repeat(2) { model.downloadPdf(tx.txId) }
        advanceUntilIdle()
        assertEquals(PdfDownloadUiEvent.Success(bytes), model.pdfDownloadEvent.value)
        coVerify(exactly = 1) { reports.downloadAmlPdf(1L, tx.txId) }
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
