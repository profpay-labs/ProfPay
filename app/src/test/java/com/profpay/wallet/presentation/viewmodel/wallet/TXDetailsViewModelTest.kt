package com.profpay.wallet.presentation.viewmodel.wallet

import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.aml.exception.AmlError
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.repository.AmlRepository
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.DownloadAmlPdfUseCase
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.config.model.FeeConfiguration
import com.profpay.domain.config.repository.ConfigRepository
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
import java.math.BigInteger

@OptIn(ExperimentalCoroutinesApi::class)
class TXDetailsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val connection = MutableStateFlow(ConnectionState())
    private val reports = mockk<AmlRepository>()
    private val profiles = mockk<ProfileLocalRepository>()
    private val pending = mockk<PendingAmlTransactionLocalRepository>()
    private val fees = mockk<ConfigRepository>()
    private val central = mockk<CentralAddressLocalRepository>()
    private val fee = FeeConfiguration("collector", 5_000_000L, 1L)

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

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { profiles.getUserId() } returns 1L
        coEvery { pending.exists(tx.txId) } returns false
        coEvery { fees.getFeeConfiguration() } returns Result.success(fee)
        coEvery { reports.getAmlReport(tx.txId, tx.receiverAddress, 1L, tx.tokenName) } returns
            Result.failure(AmlError.ReportNotFound(tx.txId))

        model = TXDetailsViewModel(
            getAmlReportUseCase = GetAmlReportUseCase(reports),
            processAmlPaymentUseCase = ProcessAmlPaymentUseCase(reports),
            downloadAmlPdfUseCase = DownloadAmlPdfUseCase(reports),
            profileLocalRepository = profiles,
            walletProfileLocalRepository = mockk(),
            transactionLocalRepository = mockk(),
            exchangeRatesLocalRepository = mockk(),
            tron = mockk(),
            centralAddressLocalRepository = central,
            pendingAmlTransactionLocalRepository = pending,
            ioDispatcher = dispatcher,
            configRepository = fees,
            network = mockk { every { state } returns connection },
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
        model.processAmlPayment(tx, fee.amlFee)
        advanceUntilIdle()
        connection.value = ConnectionState()
        advanceUntilIdle()

        assertEquals(AmlPaymentUiEvent.Idle, model.amlPaymentEvent.value)
        coVerify(exactly = 0) { central.get() }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun priceChangeRequiresNewConfirmationEvenAfterTwoTaps() = runTest(dispatcher) {
        coEvery { central.get() } returns mockk<CentralAddressLocal>()
        coEvery { fees.getFeeConfiguration() } returnsMany listOf(
            Result.success(fee),
            Result.success(fee.copy(amlFee = 7_000_000L)),
        )
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()
        assertEquals(AmlUiState.Missing, model.amlState.value)

        repeat(2) { model.processAmlPayment(tx, fee.amlFee) }
        advanceUntilIdle()
        assertInstanceOf(AmlPaymentUiEvent.Error::class.java, model.amlPaymentEvent.value)
        assertEquals(AmlFeeState.Ready(7_000_000L), model.amlFee.value)

        model.resetAmlPaymentEvent()
        model.processAmlPayment(tx, fee.amlFee)
        advanceUntilIdle()
        coVerify(exactly = 1) { central.get() }
        coVerify(exactly = 2) { fees.getFeeConfiguration() }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun pendingPaymentStartedDuringConfirmationBlocksManualPayment() = runTest(dispatcher) {
        coEvery { pending.exists(tx.txId) } returnsMany listOf(false, true)
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()

        model.processAmlPayment(tx, fee.amlFee)
        advanceUntilIdle()
        assertEquals(AmlUiState.Pending, model.amlState.value)
        assertEquals(AmlPaymentUiEvent.Idle, model.amlPaymentEvent.value)
        coVerify(exactly = 0) { central.get() }
    }

    @Test
    fun refreshingPendingRenewalKeepsLastReportAvailable() = runTest(dispatcher) {
        coEvery { pending.exists(tx.txId) } returns true
        coEvery { reports.getAmlReport(tx.txId, tx.receiverAddress, 1L, tx.tokenName) } returnsMany listOf(
            Result.success(report),
            Result.success(report.copy(amlId = "", status = AmlStatus.PENDING)),
        )

        model.loadAmlReport(tx)
        advanceUntilIdle()
        model.loadAmlReport(tx)
        advanceUntilIdle()
        assertEquals(AmlUiState.Success(report, renewing = true), model.amlState.value)
    }

    @Test
    fun providerOutageCannotBeMistakenForMissingReport() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(any(), any(), any(), any()) } returns Result.failure(AmlError.ProviderUnavailable())
        model.loadAmlReport(tx)
        model.loadAmlFee()
        advanceUntilIdle()

        assertInstanceOf(AmlUiState.Error::class.java, model.amlState.value)
        model.processAmlPayment(tx, fee.amlFee)
        advanceUntilIdle()
        coVerify(exactly = 0) { central.get() }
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
        assertEquals(AmlUiState.Pending, report.copy(status = AmlStatus.PENDING).toUiState(false))
        assertEquals(AmlUiState.Failed, report.copy(status = AmlStatus.ERROR).toUiState(false))
        assertEquals(AmlUiState.Pending, report.copy(status = AmlStatus.ERROR).toUiState(true))
        assertEquals(AmlUiState.Pending, report.copy(amlId = "").toUiState(true))
        assertInstanceOf(AmlUiState.Error::class.java, report.copy(riskScore = Double.NaN).toUiState(false))
        assertEquals(AmlUiState.Success(report), report.toUiState(false))
        assertEquals(AmlUiState.Success(report, renewing = true), report.toUiState(true))
    }

    @Test
    fun riskThresholdsMatchExistingWallet() {
        assertEquals(AMLType.LOW_RISC, report.copy(riskScore = 49.99).toAmlType())
        assertEquals(AMLType.MEDIUM_RISC, report.copy(riskScore = 50.0).toAmlType())
        assertEquals(AMLType.MEDIUM_RISC, report.copy(riskScore = 69.99).toAmlType())
        assertEquals(AMLType.HIGH_RISC, report.copy(riskScore = 70.0).toAmlType())
    }
}
