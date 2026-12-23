package com.profpay.feature.home.presentation

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.model.CoinSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.market.repository.MarketQuotesSync
import com.profpay.domain.market.repository.TradingInsightsLocalRepository
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.TokenLocal
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WalletInfoViewModel @Inject constructor(
    private val walletProfileLocalRepository: WalletProfileLocalRepository,
    transactionLocalRepository: TransactionLocalRepository,
    private val addressLocalRepository: AddressLocalRepository,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tradingInsightsLocalRepository: TradingInsightsLocalRepository,
    private val history: WalletHistorySync,
    market: MarketQuotesSync,
    private val activeWalletManager: ActiveWalletManager,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    internal val walletId = activeWalletManager.activeWalletIdFlow

    internal val syncStatus = walletId
        .flatMapLatest { history.status(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletHistoryStatus())

    fun dismissPartial(requestId: String) {
        viewModelScope.launch { history.dismissPartial(requestId) }
    }

    fun refreshBalances(): Boolean = history.requestBalanceRefresh(activeWalletManager.activeWalletId)

    internal val portfolio = walletId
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

    internal val recentTransactions = walletId.flatMapLatest { id ->
        if (id > 0) transactionLocalRepository.observeRecent(id).onStart { emit(emptyList()) }
        else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val historyPages = walletId.flatMapLatest { id ->
        if (id > 0) transactionLocalRepository.historyPages(id) else flowOf(PagingData.empty())
    }.cachedIn(viewModelScope)

    private fun sumTokens(addresses: List<AddressWithTokensLocal>): List<TokenLocal> {
        if (addresses.isEmpty()) return emptyList()

        val tokens = addresses.flatMap { it.tokens }.groupBy { it.tokenName }
        val root = addresses.firstOrNull { it.address.isGeneralAddress }

        return TokenType.entries.map { token ->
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
