package com.profpay.data.transfer.service

import com.google.protobuf.ByteString
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.network.auth.WalletRequestAuthorization
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.tron.Tron
import com.profpay.core.tron.api.TronAccountsApi
import com.profpay.core.tron.api.TronAddressApi
import com.profpay.core.tron.api.TronTransactionsApi
import com.profpay.core.tron.model.BandwidthEstimate
import com.profpay.core.tron.model.EnergyEstimate
import com.profpay.core.tron.model.SignedTransactionData
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.api.TransferApi
import com.profpay.data.transfer.dto.CreateTransferRequest
import com.profpay.data.transfer.dto.EstimateCommissionRequest
import com.profpay.data.transfer.dto.EstimateCommissionResponseDto
import com.profpay.data.transfer.repository.TransferRepositoryImpl
import com.profpay.domain.config.exception.ConfigError
import com.profpay.domain.config.model.FeeConfiguration
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable
import com.profpay.domain.transfer.exception.TransferError.FeeConfigurationUnavailable.Reason
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.usecase.ValidateTransferUseCase
import com.profpay.domain.transfer.usecase.WalletTransfers
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.math.BigDecimal
import java.math.BigInteger
import java.net.ConnectException
import java.net.SocketTimeoutException

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionProcessorTest {
    @Test
    fun recipientCheckChargesAccountCreationOnlyForTrxAndKeepsTheCorrectFeePayer() = runTest {
        val sender = WalletAddressLocal(2, 1, "Tron", "sender", "public", false, 1, 1)
        val addressApi = mockk<TronAddressApi> {
            every { isValidTronAddress("recipient") } returns true
            every { isContractAddress("recipient") } returns true
            coEvery { isAddressActivated("recipient") } returns false
            every { getCreateNewAccountFeeInSystemContract() } returns BigInteger.valueOf(250_000)
        }
        val transfers = recipientChecks(addressApi, StandardTestDispatcher(testScheduler))

        assertEquals(true, transfers.isValidRecipientAddress("recipient"))
        assertEquals(false, transfers.isAddressActivated("recipient"))
        assertEquals(
            RecipientStatus(isContract = true, isActivated = false, activationFee = null, feePayer = "reserve"),
            transfers.checkRecipient(sender, "recipient", TokenType.USDT),
        )
        verify(exactly = 0) { addressApi.getCreateNewAccountFeeInSystemContract() }

        assertEquals(
            RecipientStatus(isContract = true, isActivated = false, activationFee = BigDecimal("0.25"), feePayer = "sender"),
            transfers.checkRecipient(sender, "recipient", TokenType.TRX),
        )
        verify(exactly = 1) { addressApi.getCreateNewAccountFeeInSystemContract() }
    }

    @Test
    fun usdtCommissionQuoteUsesTransferBandwidthAndReserveBandwidth() = runTest {
        val transferBytes = 410L
        val feeBytes = 255L
        val energy = 65_000L
        val feeRequest = EstimateCommissionRequest(7L, sender.address, energy, transferBytes + feeBytes)
        val api = mockk<TransferApi> {
            coEvery { estimateCommission(feeRequest) } returns
                Response.success(EstimateCommissionResponseDto("75000", emptyList(), 42))
        }
        val transactionApi = mockk<TronTransactionsApi> {
            every { estimateBandwidth(sender.address, "recipient", any(), debit) } returns BandwidthEstimate(transferBytes)
            every { estimateEnergy(sender.address, "recipient", any(), debit) } returns EnergyEstimate(energy, BigInteger.ZERO)
            every { estimateBandwidthTrx("reserve", "fee", any(), BigInteger.valueOf(Long.MAX_VALUE)) } returns BandwidthEstimate(feeBytes)
        }
        val accountApi = mockk<TronAccountsApi> {
            every { hasEnoughBandwidth(sender.address, transferBytes) } returns false
            every { hasEnoughBandwidth("reserve", feeBytes) } returns false
        }
        val processor = TransactionProcessor(
            addressLocalRepository = mockk(),
            centralAddressLocalRepository = mockk {
                coEvery { get() } returns CentralAddressLocal(
                    address = "reserve",
                    publicKey = "public",
                    privateKey = "00",
                )
            },
            profileLocalRepository = mockk { coEvery { getUserId() } returns 7L },
            recovery = mockk(),
            transferRepository = TransferRepositoryImpl(api, Json),
            privateKeyProvider = keys,
            validateTransfer = ValidateTransferUseCase(mockk()),
            tron = mockk {
                every { transactions } returns transactionApi
                every { accounts } returns accountApi
            },
            dispatcher = StandardTestDispatcher(testScheduler),
            configRepository = mockk {
                coEvery { getFeeConfiguration() } returns Result.success(FeeConfiguration("fee", 0, 0))
            },
            network = mockk(),
        )

        val estimated = processor.estimateCommission(sender, "recipient", "USDT", debit)

        assertEquals(EstimateCommissionResult("75000", emptyList(), 42), estimated)
        coVerify(exactly = 1) { api.estimateCommission(feeRequest) }
        coVerify(exactly = 0) { api.createTransfer(any(), any()) }
    }

    @Test
    fun unavailableContractLookupReportsTheDomainNetworkError() = runTest {
        val unavailable = TronUnavailableException(IOException("Test RPC temporarily unavailable"))
        val addressApi = mockk<TronAddressApi> {
            coEvery { isAddressActivated("recipient") } returns true
            every { isContractAddress("recipient") } throws unavailable
        }
        val transfers = recipientChecks(addressApi, StandardTestDispatcher(testScheduler))

        val failure = runCatching { transfers.checkRecipient(null, "recipient", TokenType.TRX) }.exceptionOrNull()

        val cause = (failure as TransferError.NetworkError).cause
        assertTrue(cause is TronUnavailableException)
        assertEquals(unavailable.cause?.message, generateSequence(cause) { it.cause }.last().message)
    }

    private val sender = WalletAddressLocal(2, 1, "Tron", "sender", "public", false, 1, 1)
    private val debit = BigInteger.valueOf(5_000)
    private val fee = BigInteger.valueOf(1_000)
    private val received = debit - fee
    private val token = TokenBalanceLocal(1, "TRX", debit, BigInteger.ZERO)
    private val quote = EstimateCommissionResult(fee.toString(), emptyList(), 1)
    private val keys = mockk<PrivateKeyProvider> {
        coEvery { resolve(sender) } returns ByteArray(32)
    }

    @Test
    fun unsupportedTokenFailsBeforeResolvingKeysOrCreatingARequest() = runTest {
        val recovery = mockk<TransferRecovery>()
        val api = mockk<TransferApi>()
        val processor = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler))

        val result = processor.sendTransaction(
            "sender", "recipient", debit, fee, token.copy(tokenName = "unsupported"), quote, received,
            authorization = TransferAuthorization(1) { true },
        )

        assertEquals(TransferUiResult.Failure(TransferError.TokenNotFound), result)
        coVerify(exactly = 0) { keys.resolve(any()) }
        coVerify(exactly = 0) { recovery.previous(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.createTransfer(any(), any()) }
    }

    @Test
    fun invalidAmountsAndCommissionsNeverOpenTheSigningKey() = runTest {
        val recovery = mockk<TransferRecovery> {
            coEvery { previous("root", "sender", "recipient", "TRX", any()) } returns null
        }
        val api = mockk<TransferApi>()
        val processor = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler))
        val authorization = TransferAuthorization(1) { true }
        val aboveNativeLimit = BigInteger.valueOf(Long.MAX_VALUE) + BigInteger.ONE

        for ((amount, commission) in listOf(
            -debit to fee, aboveNativeLimit to fee, debit to BigInteger.ZERO, debit to aboveNativeLimit,
        )) {
            val result = processor.sendTransaction(
                "sender", "recipient", amount, commission, token, quote, received,
                authorization = authorization,
            )

            val error = (result as TransferUiResult.Failure).error
            assertTrue(error is TransferError.ValidationError || error == TransferError.InvalidCommission)
        }

        val estimateError = runCatching {
            processor.estimateCommission(sender, "recipient", "TRX", aboveNativeLimit)
        }.exceptionOrNull()
        assertTrue(estimateError is TransferError.ValidationError)
        coVerify(exactly = 0) { keys.resolve(any()) }
        coVerify(exactly = 0) { recovery.begin(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.createTransfer(any(), any()) }
    }

    @Test
    fun feeConfigurationNetworkFailureKeepsTheCauseAndPreventsSending() = runTest {
        val cause = ConfigError.FetchFailed(NetworkError.UnknownError(ConnectException()))
        assertFeeConfigurationStopsTransfer(
            StandardTestDispatcher(testScheduler), Result.failure(cause),
            FeeConfigurationUnavailable(Reason.CONNECTION, cause),
        )
    }

    @Test
    fun missingFeeAddressPreventsQuoteAndSending() = runTest {
        assertFeeConfigurationStopsTransfer(
            StandardTestDispatcher(testScheduler), Result.success(FeeConfiguration("", 0, 0)),
            FeeConfigurationUnavailable(Reason.MISSING),
        )
    }

    @Test
    fun unavailableFeeConfigurationOnTheServerPreventsSending() = runTest {
        val cause = ConfigError.ServerError(NetworkError.HttpError(503, null))
        assertFeeConfigurationStopsTransfer(
            StandardTestDispatcher(testScheduler), Result.failure(cause),
            FeeConfigurationUnavailable(Reason.UNAVAILABLE, cause),
        )
    }

    @Test
    fun lockingDuringMainSigningPreventsSigningTheCommission() = runTest {
        var unlocked = true
        val signatures = mutableListOf<String>()
        val recovery = mockk<TransferRecovery> {
            coEvery { previous("root", "sender", "recipient", "TRX", debit) } returns null
        }
        val api = mockk<TransferApi>()
        val processor = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler)) { recipient ->
            signatures.add(recipient)
            unlocked = false
        }

        val result = submit(processor, TransferAuthorization(1) { unlocked })

        assertEquals(TransferUiResult.Failure(TransferError.ConfirmationExpired), result)
        assertEquals(listOf("recipient"), signatures)
        coVerify(exactly = 0) { recovery.begin(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.createTransfer(any(), any()) }
    }

    @Test
    fun postTimeoutPreservesTheRequestAndNeverSubmitsAConcurrentDuplicate() = runTest {
        val recovery = mockk<TransferRecovery>()
        val attempt = slot<TransferAttempt>()
        coEvery { recovery.previous("root", "sender", "recipient", "TRX", debit) } returns null
        coEvery { recovery.begin(capture(attempt), received, fee, debit, any()) } returns true
        coEvery { recovery.awaitStatus(any(), rejected = false) } coAnswers {
            TransferUiResult.Pending(firstArg<TransferAttempt>().requestId)
        }

        val releasePost = CompletableDeferred<Unit>()
        val request = slot<CreateTransferRequest>()
        val requestAuthorization = slot<WalletRequestAuthorization>()
        val api = mockk<TransferApi> {
            coEvery { createTransfer(capture(request), capture(requestAuthorization)) } coAnswers {
                releasePost.await()
                throw SocketTimeoutException()
            }
        }
        val processor = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler))
        var unlocked = true
        val authorization = TransferAuthorization(1) { unlocked }

        val sending = async { submit(processor, authorization) }
        runCurrent()

        val pending = TransferUiResult.Pending(request.captured.requestId)
        assertEquals(pending.requestId, attempt.captured.requestId)
        assertEquals("root", requestAuthorization.captured.address)
        assertEquals(pending, submit(processor, authorization))

        unlocked = false
        releasePost.complete(Unit)
        assertEquals(pending, sending.await())

        val saved = TransferUiResult.Previous(pending.requestId, TransferOutcome.PENDING)
        coEvery { recovery.previous("root", "sender", "recipient", "TRX", debit) } returns saved
        val reopened = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler))

        assertEquals(saved, submit(reopened, TransferAuthorization(1) { true }))
        coVerify(exactly = 1) { recovery.begin(any(), received, fee, debit, any()) }
        coVerifyOrder {
            recovery.begin(any(), received, fee, debit, any())
            api.createTransfer(any(), any())
            recovery.awaitStatus(attempt.captured, rejected = false)
        }
        coVerify(exactly = 1) { api.createTransfer(any(), any()) }
        coVerify(exactly = 1) { keys.resolve(sender) }
        coVerify(exactly = 0) { recovery.accepted(any(), any()) }
        coVerify(exactly = 0) { recovery.discardUnsubmitted(any(), any()) }
    }

    @Test
    fun rejectionBeforeTheNetworkCallReleasesTheReservationWithoutPolling() = runTest {
        val recovery = mockk<TransferRecovery>()
        val attempt = slot<TransferAttempt>()
        coEvery { recovery.previous("root", "sender", "recipient", "TRX", debit) } returns null
        coEvery { recovery.begin(capture(attempt), received, fee, debit, any()) } returns true
        coEvery { recovery.discardUnsubmitted(any(), 1) } returns true
        val api = mockk<TransferApi> {
            coEvery { createTransfer(any(), any()) } throws WalletRequestAuthorizationRejected()
        }

        val processor = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler))
        val result = submit(processor, TransferAuthorization(1) { true })

        assertEquals(TransferUiResult.Failure(TransferError.ConfirmationExpired), result)
        coVerify(exactly = 1) { recovery.discardUnsubmitted(attempt.captured, 1) }
        coVerify(exactly = 0) { recovery.awaitStatus(any(), any()) }
    }

    @Test
    fun losingTheSessionDuringReservationPreventsThePost() = runTest {
        val recovery = mockk<TransferRecovery>()
        var unlocked = true
        coEvery { recovery.previous("root", "sender", "recipient", "TRX", debit) } returns null
        coEvery { recovery.begin(any(), received, fee, debit, any()) } answers {
            unlocked = false
            true
        }
        coEvery { recovery.discardUnsubmitted(any(), 1) } returns true

        val api = mockk<TransferApi>()
        val processor = trxProcessor(recovery, api, StandardTestDispatcher(testScheduler))
        val result = submit(processor, TransferAuthorization(1) { unlocked })

        assertEquals(TransferUiResult.Failure(TransferError.ConfirmationExpired), result)
        coVerify(exactly = 0) { api.createTransfer(any(), any()) }
        coVerify(exactly = 1) { recovery.discardUnsubmitted(any(), 1) }
    }

    private suspend fun assertFeeConfigurationStopsTransfer(
        dispatcher: CoroutineDispatcher,
        configuration: Result<FeeConfiguration>,
        expected: FeeConfigurationUnavailable,
    ) {
        val recovery = mockk<TransferRecovery> {
            coEvery { previous("root", "sender", "recipient", "TRX", debit) } returns null
        }
        val api = mockk<TransferApi>()
        val signedRecipients = mutableListOf<String>()
        val processor = trxProcessor(recovery, api, dispatcher, configuration) { signedRecipients.add(it) }

        val quoteFailure = runCatching {
            processor.estimateCommission(sender, "recipient", "TRX", debit)
        }.exceptionOrNull()
        val result = submit(processor, TransferAuthorization(1) { true })

        assertEquals(expected, quoteFailure)
        assertEquals(TransferUiResult.Failure(expected), result)
        assertTrue(signedRecipients.isEmpty())
        coVerify(exactly = 0) { api.estimateCommission(any()) }
        coVerify(exactly = 0) { recovery.begin(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.createTransfer(any(), any()) }
    }

    private suspend fun submit(processor: WalletTransfers, authorization: TransferAuthorization) =
        processor.sendTransaction("sender", "recipient", debit, fee, token, quote, received, authorization = authorization)

    private fun trxProcessor(
        recovery: TransferRecovery,
        api: TransferApi,
        dispatcher: CoroutineDispatcher,
        feeConfiguration: Result<FeeConfiguration> = Result.success(FeeConfiguration("fee", 0, 0)),
        onSign: (recipient: String) -> Unit = {},
    ): WalletTransfers {
        val signed = SignedTransactionData("tx", ByteString.copyFrom(byteArrayOf(1)), 120_000L)
        val addressApi = mockk<TronAddressApi> {
            coEvery { isAddressActivated("recipient") } returns true
            every { getTrxBalance("sender") } returns debit
        }
        val transactionApi = mockk<TronTransactionsApi> {
            every { estimateBandwidthTrx(any(), any(), any(), any()) } returns BandwidthEstimate(200)
            every { getSignedTrxTransaction(any(), any(), any(), any()) } answers {
                onSign(secondArg())
                signed
            }
        }
        val accountApi = mockk<TronAccountsApi> {
            every { hasEnoughBandwidth("sender", 200) } returns true
        }
        val tron = mockk<Tron> {
            every { addressUtilities } returns addressApi
            every { transactions } returns transactionApi
            every { accounts } returns accountApi
        }

        return TransactionProcessor(
            addressLocalRepository = mockk {
                coEvery { getByAddress("sender") } returns sender
                coEvery { getGeneralAddressByWalletId(1) } returns "root"
            },
            centralAddressLocalRepository = mockk(),
            profileLocalRepository = mockk { coEvery { getUserId() } returns 7L },
            recovery = recovery,
            transferRepository = TransferRepositoryImpl(api, Json),
            privateKeyProvider = keys,
            validateTransfer = ValidateTransferUseCase(mockk {
                coEvery { isAddressActivated("sender") } returns true
                coEvery { getTrxBalance("sender") } returns debit.toTokenAmount()
            }),
            tron = tron,
            dispatcher = dispatcher,
            configRepository = mockk {
                coEvery { getFeeConfiguration() } returns feeConfiguration
            },
            network = mockk { every { state } returns MutableStateFlow(ConnectionState()) },
        )
    }

    private fun recipientChecks(addresses: TronAddressApi, dispatcher: CoroutineDispatcher): WalletTransfers =
        TransactionProcessor(
            addressLocalRepository = mockk(),
            centralAddressLocalRepository = mockk {
                coEvery { get() } returns CentralAddressLocal(
                    address = "reserve",
                    publicKey = "public",
                    privateKey = "fixture",
                )
            },
            profileLocalRepository = mockk(),
            recovery = mockk(),
            transferRepository = mockk(),
            privateKeyProvider = mockk(),
            validateTransfer = mockk(),
            tron = mockk<Tron> { every { addressUtilities } returns addresses },
            dispatcher = dispatcher,
            configRepository = mockk(),
            network = mockk(),
        )

}
