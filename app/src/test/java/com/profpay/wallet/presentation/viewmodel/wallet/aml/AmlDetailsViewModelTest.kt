package com.profpay.wallet.presentation.viewmodel.wallet.aml

import androidx.lifecycle.viewModelScope
import com.google.protobuf.ByteString
import com.profpay.core.network.auth.WalletAuthProvider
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
import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal
import com.profpay.domain.aml.model.AmlReport
import com.profpay.domain.aml.model.AmlRequestAuthorization
import com.profpay.domain.aml.model.AmlStatus
import com.profpay.domain.aml.repository.AmlRepository
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import com.profpay.domain.aml.usecase.DownloadAmlPdfUseCase
import com.profpay.domain.aml.usecase.GetAmlReportUseCase
import com.profpay.domain.aml.usecase.AmlPaymentOutcome
import com.profpay.domain.aml.usecase.PayAmlReport
import com.profpay.domain.aml.usecase.ProcessAmlPaymentUseCase
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.wallet.presentation.ui.screens.wallet.AMLType
import com.profpay.wallet.presentation.ui.screens.wallet.aml.toAmlType
import com.profpay.wallet.security.WalletAmlAccess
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AmlDetailsViewModelTest {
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
    private val selection = MutableStateFlow(ActiveWalletManager.Selection(tx.walletId))
    private val wallets = mockk<ActiveWalletManager> {
        every { activeWalletSelection } returns selection
    }
    private val auth = mockk<WalletAuthProvider> {
        every { getWalletAddress() } returns "root"
        coEvery { awaitWalletAddress(tx.walletId) } returns "root"
    }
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
        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns null
        coEvery { pending.markAsSuccessful(tx.hash, tx.address, tx.token) } returns Unit
        coEvery { pending.markAsError(1L) } returns Unit
        coEvery { pending.insert(any()) } returns 1L
        coEvery { central.get() } returns mockk<CentralAddressLocal> { every { address } returns "central" }
        coEvery { reports.quoteAmlPayment("central", any()) } returns Result.success(quote)
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returns
            Result.failure(AmlError.ReportNotFound(tx.hash))

        coEvery { pending.blockingPayment(other.hash, other.address, other.token) } returns null
        coEvery { reports.getAmlReport(other.hash, other.address, 1L, other.token, any(), any(), any()) } returns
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
            auth = auth,
            ioDispatcher = dispatcher,
        )

        model = newModel(payments)
        card = checkNotNull(model.open(tx))
    }

    private fun newModel(payment: PayAmlReport) = AmlDetailsViewModel(
        getReport = GetAmlReportUseCase(reports),
        payment = payment,
        reports = reports,
        downloadReport = DownloadAmlPdfUseCase(reports),
        pendingPayments = pending,
        network = network,
        access = WalletAmlAccess(wallets, lock, auth, profiles),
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
        coEvery { reports.quoteAmlPayment("central", any()) } returnsMany listOf(Result.success(quote), Result.success(updated))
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
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), Long.MAX_VALUE)
            every { estimateBandwidthTrx("central", "collector", any(), amount) } returns BandwidthEstimate(267)
        }
        coEvery { reports.quoteAmlPayment("central", any()) } returnsMany listOf(Result.success(quote), Result.success(updated))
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
    fun busySystemTrxClearsTheUnsentPayment() = runTest(dispatcher) {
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
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), Long.MAX_VALUE)
            every { estimateBandwidthTrx("central", "collector", any(), amount) } returns BandwidthEstimate(267)
        }
        coEvery { reports.quoteAmlPayment("central", any()) } returns Result.success(quote)
        coEvery {
            reports.createAmlPayment(
                1L, tx.hash, tx.address, quote.paymentAddress, 267, any(), tx.token, quote.serviceFeeSun, any(),
            )
        } returns Result.failure(AmlError.PayerBusy)

        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()
        model.pay(card, quote)
        advanceUntilIdle()

        assertInstanceOf(AmlPaymentUiEvent.Error::class.java, model.state.value.payment)
        assertEquals(AmlUiState.Missing, model.state.value.report)
        coVerify(exactly = 1) { pending.markAsError(1L) }
        coVerify(exactly = 1) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun pendingPaymentStartedDuringConfirmationBlocksManualPayment() = runTest(dispatcher) {
        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()

        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns PendingAmlTransactionLocal(id = 1L, txId = tx.hash)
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
        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } answers { PendingAmlTransactionLocal(id = 1L, txId = tx.hash).takeIf { saved } }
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
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), Long.MAX_VALUE)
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

        coEvery { pending.insert(any(), automatic = true) } answers {
            saved = true
            1L
        }
        val authorization = AmlRequestAuthorization(1L, "root") { true }
        val auto = async { payments.pay(tx.address, tx.hash, tx.token, automatic = true, authorization = authorization) }
        val manual = async { payments.pay(tx.address, tx.hash, tx.token, confirmedQuote = quote, authorization = authorization) }
        assertEquals(AmlPaymentOutcome.Pending, auto.await())
        assertEquals(AmlPaymentOutcome.Pending, manual.await())
        coVerify(exactly = 1) { reports.quoteAmlPayment("central", any()) }
        val reopened = newModel(payments)
        val current = checkNotNull(reopened.open(tx))
        reopened.loadReport(current)?.join()
        assertInstanceOf(AmlUiState.Pending::class.java, reopened.state.value.report)

        reopened.pay(current, quote)
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returns Result.success(report)
        reopened.loadReport(current)?.join()

        assertEquals(AmlUiState.Success(report), reopened.state.value.report)
        coVerify(exactly = 1) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { pending.markAsError(1L) }
    }

    @Test
    fun reportErrorWithoutPaymentIdentityCannotReleaseAnUncertainPayment() = runTest(dispatcher) {
        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns PendingAmlTransactionLocal(id = 1L, txId = tx.hash)
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returns
            Result.success(report.copy(id = 0, amlId = "", status = AmlStatus.ERROR))

        model.loadReport(card)?.join()
        model.pay(card, quote)
        advanceUntilIdle()

        assertEquals(AmlUiState.Pending(delayed = true), model.state.value.report)
        coVerify(exactly = 0) { pending.markAsError(any()) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun reportArrivesWithoutPushAndClearsLocalPayment() = runTest(dispatcher) {
        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns PendingAmlTransactionLocal(id = 1L, txId = tx.hash)
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returnsMany listOf(
            Result.success(report.copy(amlId = "", status = AmlStatus.PENDING)),
            Result.success(report),
        )

        model.loadReport(card)?.join()
        assertEquals(AmlUiState.Pending(), model.state.value.report)

        model.loadReport(card)?.join()
        assertEquals(AmlUiState.Success(report), model.state.value.report)
        coVerify(exactly = 1) { pending.markAsSuccessful(tx.hash, tx.address, tx.token) }
    }

    @Test
    fun failedRenewalKeepsPdfAvailableAndNeverCreatesPayment() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returns Result.success(report)
        coEvery { reports.renewAmlReport(tx.hash, tx.address, 1L, tx.token, any()) } returns
            Result.failure(AmlError.ProviderUnavailable())

        model.loadReport(card)?.join()
        model.renew(card)
        advanceUntilIdle()

        assertEquals(AmlUiState.Success(report, refreshFailed = true), model.state.value.report)
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun providerOutageCannotBeMistakenForMissingReport() = runTest(dispatcher) {
        coEvery { reports.getAmlReport(any(), any(), any(), any(), any(), any(), any()) } returns Result.failure(AmlError.ProviderUnavailable())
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
        coVerify(exactly = 0) { reports.downloadAmlPdf(any(), any(), any(), any(), any()) }
    }

    @Test
    fun paymentFailureUnlocksOnlyTheAttemptIdentifiedByTheServer() = runTest(dispatcher) {
        val attempt = PendingAmlTransactionLocal(id = 1L, txId = tx.hash, paymentTxId = "current-payment")
        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns attempt
        val failure = report.copy(status = AmlStatus.ERROR, paymentTxId = "current-payment")
        coEvery {
            reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), "current-payment", any())
        } returns Result.success(failure)

        model.loadReport(card)
        advanceUntilIdle()

        assertEquals(AmlUiState.Failed, model.state.value.report)
        coVerify(exactly = 1) { pending.markAsError(1L) }
    }

    @Test
    fun repeatedDownloadUsesOneRequest() = runTest(dispatcher) {
        val bytes = byteArrayOf(1, 2, 3)
        coEvery { reports.downloadAmlPdf(1L, tx.hash, tx.address, tx.token, any()) } returns Result.success(bytes)

        repeat(2) { model.downloadPdf(card) }
        advanceUntilIdle()
        assertEquals(PdfDownloadUiEvent.Success(bytes), model.state.value.pdf)
        coVerify(exactly = 1) { reports.downloadAmlPdf(1L, tx.hash, tx.address, tx.token, any()) }
    }

    @Test
    fun reopenedCardRestoresPaymentBeforeNetworkAndKeepsItDuringProviderOutage() = runTest(dispatcher) {
        model.close(card)
        val reopened = newModel(payments)
        val reopenedCard = checkNotNull(reopened.open(tx))
        coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns PendingAmlTransactionLocal(id = 1L, txId = tx.hash)

        reopened.loadReport(reopenedCard, allowNetwork = false)?.join()
        assertEquals(AmlUiState.Pending(), reopened.state.value.report)
        coVerify(exactly = 0) { reports.getAmlReport(any(), any(), any(), any(), any(), any(), any()) }

        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returns
            Result.failure(AmlError.ProviderUnavailable())
        reopened.loadReport(reopenedCard)?.join()
        assertEquals(AmlUiState.Pending(delayed = true), reopened.state.value.report)

        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } returns Result.success(report)
        reopened.loadReport(reopenedCard)?.join()

        assertEquals(AmlUiState.Success(report), reopened.state.value.report)
        coVerify(exactly = 1) { pending.markAsSuccessful(tx.hash, tx.address, tx.token) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun oldConfirmationCannotPayAnotherCardEvenWhenTheirQuotesMatch() = runTest(dispatcher) {
        model.loadReport(card)?.join()
        model.loadFee(card)
        runCurrent()
        assertEquals(AmlFeeState.Ready(quote), model.state.value.fee)

        val nextCard = checkNotNull(model.open(other))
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
                SignedTransactionData("payment", ByteString.copyFromUtf8("signed-test"), Long.MAX_VALUE)
            every { estimateBandwidthTrx("central", "collector", any(), amount) } returns BandwidthEstimate(267)
        }

        model.loadReport(card)?.join()
        model.loadFee(card)
        runCurrent()
        model.pay(card, quote)
        checkStarted.await()

        val nextCard = checkNotNull(model.open(other))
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
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } coAnswers {
            withContext(NonCancellable) { reportResult.await() }
        }
        coEvery { reports.downloadAmlPdf(1L, tx.hash, tx.address, tx.token, any()) } coAnswers {
            withContext(NonCancellable) { pdfResult.await() }
        }
        val otherReport = report.copy(amlId = "other-report")
        coEvery { reports.getAmlReport(other.hash, other.address, 1L, other.token, any(), any(), any()) } returns Result.success(otherReport)
        coEvery { pending.markAsSuccessful(other.hash, other.address, other.token) } returns Unit

        model.loadReport(card)
        model.downloadPdf(card)
        runCurrent()
        val nextCard = checkNotNull(model.open(other))
        model.loadReport(nextCard)?.join()

        reportResult.complete(Result.success(report))
        pdfResult.complete(Result.success(byteArrayOf(1, 2, 3)))
        advanceUntilIdle()

        assertEquals(nextCard, model.state.value.card)
        assertEquals(AmlUiState.Success(otherReport), model.state.value.report)
        assertEquals(PdfDownloadUiEvent.Idle, model.state.value.pdf)
        coVerify(exactly = 0) { pending.markAsSuccessful(tx.hash, tx.address, tx.token) }
    }

    @Test
    fun lateQuoteCannotReplaceTheNextCardsPrice() = runTest(dispatcher) {
        val firstQuote = CompletableDeferred<Result<AmlPaymentQuote>>()
        val newQuote = quote.copy(bandwidthFeeSun = 920_000, totalSun = 1_920_000)
        var quotes = 0
        coEvery { reports.quoteAmlPayment("central", any()) } coAnswers {
            if (++quotes == 1) withContext(NonCancellable) { firstQuote.await() } else Result.success(newQuote)
        }

        model.loadReport(card)?.join()
        model.loadFee(card)
        runCurrent()

        val nextCard = checkNotNull(model.open(other))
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
        coEvery { payment.quote(any()) } returns quote
        coEvery { payment.pay(tx.address, tx.hash, tx.token, quote, false, any(), any()) } coAnswers {
            coEvery { pending.blockingPayment(tx.hash, tx.address, tx.token) } returns PendingAmlTransactionLocal(id = 1L, txId = tx.hash)
            result.await()
        }
        val details = newModel(payment)
        val original = checkNotNull(details.open(tx))
        details.loadReport(original)?.join()
        details.loadFee(original)
        runCurrent()
        details.pay(original, quote)
        runCurrent()

        val different = checkNotNull(details.open(other))
        details.loadReport(different)?.join()
        result.complete(AmlPaymentOutcome.Accepted)
        advanceUntilIdle()
        assertEquals(AmlUiState.Missing, details.state.value.report)
        assertEquals(AmlPaymentUiEvent.Idle, details.state.value.payment)

        val reopened = checkNotNull(details.open(tx))
        details.loadReport(reopened)?.join()

        assertEquals(AmlUiState.Pending(delayed = true), details.state.value.report)
        coVerify(exactly = 1) { payment.pay(any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun changingWalletAndReturningCannotSubmitTheOldConfirmation() = runTest(dispatcher) {
        model.loadReport(card)?.join()
        model.loadFee(card)
        advanceUntilIdle()
        assertEquals(AmlFeeState.Ready(quote), model.state.value.fee)

        val authorizationReady = CompletableDeferred<Unit>()
        val resume = CompletableDeferred<Unit>()
        coEvery { profiles.getUserId() } coAnswers {
            authorizationReady.complete(Unit)
            resume.await()
            1L
        }
        model.pay(card, quote)
        authorizationReady.await()

        selection.value = ActiveWalletManager.Selection(other.walletId + 1)
        assertNull(model.open(tx))
        selection.value = ActiveWalletManager.Selection(tx.walletId)
        resume.complete(Unit)
        advanceUntilIdle()

        assertFalse(model.isCurrent(card))
        assertNull(model.state.value.card)
        coVerify(exactly = 0) { pending.insert(any(), any()) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun lockingRevokesInFlightReportAndPdfEvenAfterImmediateUnlock() = runTest(dispatcher) {
        val reportResult = CompletableDeferred<Result<AmlReport>>()
        val pdfResult = CompletableDeferred<Result<ByteArray>>()
        val authorized = mutableListOf<AmlRequestAuthorization>()
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } coAnswers {
            authorized.add(arg(4))
            withContext(NonCancellable) { reportResult.await() }
        }
        coEvery { reports.downloadAmlPdf(1L, tx.hash, tx.address, tx.token, any()) } coAnswers {
            authorized.add(arg(4))
            withContext(NonCancellable) { pdfResult.await() }
        }

        model.loadReport(card)
        model.downloadPdf(card)
        runCurrent()
        assertEquals(2, authorized.size)
        assertTrue(authorized.all { it.userId == 1L && it.walletAddress == "root" && it.isCurrent() })

        lock.lock()
        lock.unlock()
        assertFalse(model.isCurrent(card))
        assertTrue(authorized.none { it.isCurrent() })
        model.pay(card, quote)
        model.downloadPdf(card)

        reportResult.complete(Result.success(report))
        pdfResult.complete(Result.success(byteArrayOf(1, 2, 3)))
        advanceUntilIdle()

        assertNull(model.state.value.card)
        assertEquals(PdfDownloadUiEvent.Idle, model.state.value.pdf)
        coVerify(exactly = 0) { pending.markAsSuccessful(tx.hash, tx.address, tx.token) }
        coVerify(exactly = 0) { reports.createAmlPayment(any(), any(), any(), any(), any(), any(), any(), any(), any()) }

        val reopened = checkNotNull(model.open(tx))
        coEvery { reports.getAmlReport(tx.hash, tx.address, 1L, tx.token, any(), any(), any()) } coAnswers {
            assertTrue(arg<AmlRequestAuthorization>(4).isCurrent())
            Result.success(report)
        }
        model.loadReport(reopened)?.join()
        assertEquals(AmlUiState.Success(report), model.state.value.report)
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
