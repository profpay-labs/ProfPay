package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import com.profpay.domain.wallet.repository.WalletAddressQueries
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.feature.transfer.presentation.details.TXDetailsViewModel
import com.profpay.feature.transfer.presentation.details.TransactionDetailsState
import com.profpay.feature.transfer.presentation.navigation.TransactionDetails
import com.profpay.feature.wallet.presentation.address.WalletAddressState
import com.profpay.feature.wallet.presentation.address.WalletAddressViewModel
import com.profpay.feature.wallet.presentation.navigation.WalletAddress
import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito

class WalletDetailRoutesTest {
    @Test
    fun restoredTransactionArgumentSelectsOnlyThatRowAndRetainsAmlFocus(): Unit = runBlocking {
        val transactions = Mockito.mock(TransactionLocalRepository::class.java)
        val wallets = Mockito.mock(WalletProfileLocalRepository::class.java)
        val rates = Mockito.mock(ExchangeRatesLocalRepository::class.java)
        val transaction = Transaction(
            id = 41L,
            txId = "fixture",
            senderAddressId = null,
            receiverAddressId = null,
            senderAddress = "sender",
            receiverAddress = "recipient",
            walletId = 7L,
            tokenName = "TRX",
            amount = BigInteger.ONE,
            timestamp = 1_700_000_000_000L,
            status = "Success",
            isProcessed = false,
            type = TransactionType.RECEIVE,
            statusCode = TransactionStatusCode.SUCCESS,
            commission = BigInteger.ZERO,
        )
        val row = MutableStateFlow<Transaction?>(transaction)
        Mockito.`when`(transactions.observeById(41L)).thenReturn(row)
        Mockito.`when`(rates.getRate(BinanceSymbol.TRX_USDT.symbol)).thenReturn(0.0)

        val route = SavedStateHandle(mapOf("transactionId" to 41L, "focusAml" to true))
            .toRoute<TransactionDetails>()
        val viewModel = TXDetailsViewModel(
            wallets, transactions, rates, Dispatchers.IO, route.transactionId, route.focusAml,
        )

        val details = withTimeout(5_000) { viewModel.state.first { it is TransactionDetailsState.Ready } }
        assertEquals(transaction, (details as TransactionDetailsState.Ready).transaction)
        assertTrue(viewModel.focusAml)

        row.value = null

        withTimeout(5_000) { viewModel.state.first { it == TransactionDetailsState.Unavailable } }
        Mockito.verify(transactions).observeById(41L)
    }

    @Test
    fun switchingWalletHidesTheRestoredAddressInsteadOfLookingUpAnotherCell(): Unit = runBlocking {
        val addresses = Mockito.mock(AddressLocalRepository::class.java)
        val transactions = Mockito.mock(TransactionLocalRepository::class.java)
        val active = Mockito.mock(ActiveWalletManager::class.java)
        val wallet = MutableStateFlow(7L)
        val address = WalletAddressLocal(9L, 7L, "Tron", "fixture", "public", false, 1, 1)
        val row = MutableStateFlow<AddressWithTokensLocal?>(AddressWithTokensLocal(address, emptyList()))
        Mockito.`when`(active.activeWalletIdFlow).thenReturn(wallet)
        Mockito.`when`(addresses.observeAddressWithTokensByAddress("fixture")).thenReturn(row)

        val route = SavedStateHandle(mapOf("address" to "fixture", "tokenName" to "TRX"))
            .toRoute<WalletAddress>()
        val viewModel = WalletAddressViewModel(
            addresses, transactions, active, route.address, route.tokenName,
            Mockito.mock(WalletAddressQueries::class.java), Dispatchers.IO,
        )
        withTimeout(5_000) { viewModel.state.first { it is WalletAddressState.Ready } }
        assertEquals("TRX", viewModel.initialTokenName)

        wallet.value = 8L

        withTimeout(5_000) { viewModel.state.first { it == WalletAddressState.Unavailable } }
        Mockito.verify(addresses).observeAddressWithTokensByAddress("fixture")
    }
}
