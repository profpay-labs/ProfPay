package com.profpay.data.transfer.service

import com.profpay.core.database.AppDatabase
import com.profpay.core.database.dao.wallet.TransferAttemptDao
import com.profpay.core.database.entities.wallet.TransferAttempt
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.domain.security.PrivateKeyProvider
import com.profpay.domain.transfer.exception.TransferError
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.TransferRequestStatus
import com.profpay.domain.transfer.model.TransferRequestStatus.State
import com.profpay.domain.transfer.model.TransferUiResult
import com.profpay.domain.transfer.repository.BalanceChecker
import com.profpay.domain.transfer.repository.TransferRepository
import com.profpay.domain.transfer.usecase.ValidateTransferUseCase
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.TokenBalanceLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class TransferRecoveryTest {
    private val attempt = TransferAttempt("request", "owner", "sender", "recipient", "TRX", "5", "tx", 100_000)

    @Test
    fun maxTrxIncludesFeesAndRespectsFreshBalance() = runTest {
        val checker = mockk<BalanceChecker>()
        val validator = ValidateTransferUseCase(checker)
        val full = ValidateTransferUseCase.Params(
            senderAddress = "sender",
            commissionAddress = "sender",
            tokenType = TokenType.TRX,
            tokenBalance = "18".toBigDecimal(),
            amount = "18".toBigDecimal(),
            commission = "0.27".toBigDecimal(),
            activationFee = "1".toBigDecimal(),
        )
        coEvery { checker.isAddressActivated("sender") } returns true
        coEvery { checker.getTrxBalance("sender") } returns "18".toBigDecimal()

        assertTrue(validator.validate(full).isSuccess)
        assertTrue(validator.validate(full.copy(amount = "1.27".toBigDecimal())).isFailure)

        coEvery { checker.getTrxBalance("sender") } returns "10".toBigDecimal()
        assertTrue(validator.validate(full).exceptionOrNull() is TransferError.AmountExceedsBalance)
    }

    @Test
    fun onlyServerTimeCanExpireAnUnacceptedRequest() {
        val missing = TransferRequestStatus("request", State.NOT_FOUND, null, null)

        assertEquals(TransferOutcome.PENDING, attempt.resolve(missing))
        assertEquals(TransferOutcome.PENDING, attempt.resolve(missing.copy(checkedAtMs = 160_000)))

        val expired = missing.copy(checkedAtMs = 160_001)

        assertEquals(TransferOutcome.FAILED, attempt.resolve(expired))
        assertEquals(TransferOutcome.PENDING, attempt.copy(accepted = true).resolve(expired))
        assertEquals(TransferOutcome.PENDING, attempt.resolve(expired.copy(requestId = "other")))
        assertEquals(TransferOutcome.PENDING, attempt.resolve(expired.copy(txId = "other")))
    }

    @Test
    fun unknownOrUnrelatedStatusIsNotFinal() {
        val status = TransferRequestStatus("request", State.CONFIRMED, "tx", null)

        assertEquals(TransferOutcome.PENDING, attempt.resolve(status.copy(requestId = "other")))
        assertEquals(TransferOutcome.PENDING, attempt.resolve(status.copy(txId = "other")))
        assertEquals(TransferOutcome.PENDING, attempt.resolve(status.copy(state = State.NOT_FOUND)))
        assertEquals(TransferOutcome.PENDING, attempt.resolve(status.copy(state = State.PARTIAL)))
    }

    @Test
    fun checksBothTheMainPaymentAndCommission() {
        val status = TransferRequestStatus("request", State.PARTIAL, "tx", "CONFIRMED", "FAILED")

        assertEquals(TransferOutcome.ONLY_MAIN, attempt.resolve(status))
        assertEquals(
            TransferOutcome.ONLY_COMMISSION,
            attempt.resolve(
                status.copy(
                    mainStatus = "FAILED", commissionStatus = "CONFIRMED",
                )
            )
        )
        assertEquals(TransferOutcome.CONFIRMED, attempt.resolve(status.copy(state = State.CONFIRMED)))
        assertEquals(TransferOutcome.FAILED, attempt.resolve(status.copy(state = State.FAILED)))
    }

    @Test
    fun inactiveWalletStopsBeforeReadingOrSending() = runTest {
        val db = mockk<AppDatabase>()
        val auth = mockk<WalletAuthProvider>()
        val repository = mockk<TransferRepository>()
        val requests = mockk<TransferRequestStore>()

        val recovery = TransferRecovery(db, repository, requests, auth)

        for (address in listOf(null, "another")) {
            every { auth.getWalletAddress() } returns address

            val result = recovery.previous("owner", "sender", "recipient", "TRX", BigInteger.valueOf(5))
            assertEquals(TransferUiResult.Failure(TransferError.WalletUnavailable), result)
        }

        verify(exactly = 0) { db.getTransferAttemptDao() }
        coVerify(exactly = 0) { requests.migrate(any()) }
        coVerify(exactly = 0) { repository.getRequestStatus(any()) }
        coVerify(exactly = 0) { repository.createTransfer(any(), any(), any()) }
    }

    @Test
    fun switchingWalletDuringStatusCheckKeepsTheOriginalAttempt() = runTest {
        val db = mockk<AppDatabase>()
        val dao = mockk<TransferAttemptDao>()
        val auth = mockk<WalletAuthProvider>()
        val repository = mockk<TransferRepository>()
        val requests = mockk<TransferRequestStore>(relaxUnitFun = true)

        val recovery = TransferRecovery(db, repository, requests, auth)
        var current = "owner"

        every { auth.getWalletAddress() } answers { current }
        every { db.getTransferAttemptDao() } returns dao
        coEvery { dao.find("owner", "sender", "recipient", "TRX", "5") } returns attempt
        coEvery { dao.byId("request") } returns attempt
        coEvery { repository.getRequestStatus("request") } coAnswers {
            current = "another"
            Result.success(TransferRequestStatus("request", State.CONFIRMED, "tx", null))
        }

        val result = recovery.previous("owner", "sender", "recipient", "TRX", BigInteger.valueOf(5))

        assertEquals(TransferUiResult.Failure(TransferError.WalletUnavailable), result)
        coVerify(exactly = 0) { dao.dismiss(any()) }
        coVerify(exactly = 0) { dao.finish(any(), any()) }
    }

    @Test
    fun aTimeoutOnlyRetriesStatusReads() = runTest {
        val auth = mockk<WalletAuthProvider>()
        val repository = mockk<TransferRepository>()
        val dao = mockk<TransferAttemptDao>()
        val db = mockk<AppDatabase> { every { getTransferAttemptDao() } returns dao }
        coEvery { dao.byId("request") } returns attempt
        val recovery = TransferRecovery(db, repository, mockk(), auth)

        every { auth.getWalletAddress() } returns "owner"
        coEvery { repository.getRequestStatus("request") } returns Result.failure(java.net.SocketTimeoutException())

        assertEquals(TransferUiResult.Pending("request"), recovery.awaitStatus(attempt, rejected = false))

        coVerify(exactly = 19) { repository.getRequestStatus("request") }
        coVerify(exactly = 0) { repository.createTransfer(any(), any(), any()) }
    }

    @Test
    fun repeatDoesNotAccessKeysOrSubmitAnotherTransfer() = runTest {
        val addresses = mockk<AddressLocalRepository>()
        val keys = mockk<PrivateKeyProvider>()
        val recovery = mockk<TransferRecovery>()
        val repository = mockk<TransferRepository>()

        val sender = WalletAddressLocal(2, 1, "Tron", "sender", "public", false, 1, 1)
        val token = TokenBalanceLocal(1, "TRX", BigInteger.TEN, BigInteger.ZERO)
        val previous = TransferUiResult.Previous("request", TransferOutcome.CONFIRMED)
        val amount = BigInteger.valueOf(5)

        coEvery { addresses.getByAddress("sender") } returns sender
        coEvery { addresses.getGeneralAddressByWalletId(1) } returns "owner"
        coEvery { recovery.previous("owner", "sender", "recipient", "TRX", amount) } returns previous

        val connection = MutableStateFlow(ConnectionState(internet = false))
        val processor = TransactionProcessor(
            addressLocalRepository = addresses,
            centralAddressLocalRepository = mockk(),
            profileLocalRepository = mockk(),
            recovery = recovery,
            transferRepository = repository,
            privateKeyProvider = keys,
            validateTransfer = mockk(),
            tron = mockk(),
            dispatcher = StandardTestDispatcher(testScheduler),
            configRepository = mockk(),
            network = mockk { every { state } returns connection },
        )

        val offline = processor.sendTransaction(
            "sender", "recipient", amount, BigInteger.ONE, token, EstimateCommissionResult.EMPTY, amount - BigInteger.ONE,
            authorization = TransferAuthorization(1) { true },
        )

        assertTrue(offline is TransferUiResult.Failure && offline.error is TransferError.NetworkError)
        coVerify(exactly = 0) { addresses.getByAddress(any()) }

        connection.value = ConnectionState()
        val result = processor.sendTransaction(
            "sender", "recipient", amount, BigInteger.ONE, token, EstimateCommissionResult.EMPTY, amount - BigInteger.ONE,
            authorization = TransferAuthorization(1) { true },
        )

        assertEquals(previous, result)
        coVerify(exactly = 0) { keys.resolve(any()) }
        coVerify(exactly = 0) { repository.createTransfer(any(), any(), any()) }
    }
}
