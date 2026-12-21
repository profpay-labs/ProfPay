package com.profpay.wallet.presentation.viewmodel.wallet

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.model.CoinSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.market.repository.TradingInsightsLocalRepository
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.initializer.MarketSync
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WalletInfoViewModel @Inject constructor(
    private val walletProfileLocalRepository: WalletProfileLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val addressLocalRepository: AddressLocalRepository,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tradingInsightsLocalRepository: TradingInsightsLocalRepository,
    private val history: WalletHistorySync,
    market: MarketSync,
    private val activeWalletManager: ActiveWalletManager,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    val syncStatus = activeWalletManager.activeWalletIdFlow
        .flatMapLatest { history.status(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletHistoryStatus())

    fun dismissPartial(requestId: String) {
        viewModelScope.launch { history.dismissPartial(requestId) }
    }

    fun refreshBalances(): Boolean = history.requestBalanceRefresh(activeWalletManager.activeWalletId)

    internal val portfolio = activeWalletManager.activeWalletIdFlow
        .flatMapLatest { walletId ->
            val name = walletProfileLocalRepository
                .observeAll()
                .map { wallets -> wallets.firstOrNull { it.id == walletId }?.name.orEmpty() }
                .distinctUntilChanged()
            val tokens = addressLocalRepository.observeAllSotsWithTokens(walletId).map(::sumTokens)

            val snapshot = combine(name, tokens, market.revision) { walletName, assets, _ ->
                loadPortfolio(walletName, assets)
            }

            snapshot.onStart { emit(WalletPortfolio()) }
        }.flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), WalletPortfolio())

    val transactionsByDate = activeWalletManager.activeWalletIdFlow
        .flatMapLatest(transactionLocalRepository::observeAllByWalletId)
        .map { transactions ->
            // Дата заголовка и время в строке должны относиться к одному часовому поясу.
            val zone = ZoneId.systemDefault()
            transactions.sortedByDescending { it.timestamp }
                .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
                .values.toList()
        }
        .flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun sumTokens(addresses: List<AddressWithTokensLocal>): List<TokenLocal> {
        if (addresses.isEmpty()) return emptyList()

        val tokens = addresses.flatMap { it.tokens }.groupBy { it.tokenName }
        val root = addresses.firstOrNull { it.address.isGeneralAddress }

        return TokenName.entries.map { token ->
            val displayAddress = root?.takeIf { address -> address.tokens.any { it.tokenName == token.tokenName } }
                ?: addresses.first()
            val available = tokens[token.tokenName].orEmpty().sumOf { it.availableBalance }

            TokenLocal(addressId = displayAddress.address.id, tokenName = token.tokenName, balance = available)
        }
    }

    private suspend fun loadPortfolio(walletName: String, tokens: List<TokenLocal>): WalletPortfolio {
        if (tokens.isEmpty()) return WalletPortfolio(walletName = walletName)

        val rate = readQuote {
            val current = exchangeRatesLocalRepository.getRate(BinanceSymbol.TRX_USDT.symbol)
            current.takeIf { it.isFinite() && it > 0 }?.toBigDecimal()
        } ?: BigDecimal.ZERO

        val changes = buildMap {
            readChange(CoinSymbol.USDT_TRC20)?.let { put("USDT", it) }
            readChange(CoinSymbol.TRON)?.let { put("TRX", it) }
        }

        return valuePortfolio(walletName, tokens, rate, changes)
    }

    private suspend fun readChange(symbol: CoinSymbol): Double? = readQuote {
        if (tradingInsightsLocalRepository.exists(symbol.id)) {
            tradingInsightsLocalRepository.getPriceChange24h(symbol.id).takeIf(Double::isFinite)
        } else {
            null
        }
    }

    private suspend fun <T> readQuote(read: suspend () -> T?): T? = try {
        read()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.w("WalletViewModel", "Котировка недоступна (${error.javaClass.simpleName})")
        null
    }
}
