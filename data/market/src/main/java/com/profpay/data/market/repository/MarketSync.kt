package com.profpay.data.market.repository

import android.util.Log
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.model.CoinSymbol
import com.profpay.domain.market.model.local.ExchangeRateLocal
import com.profpay.domain.market.model.local.TradingInsightsLocal
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.market.repository.MarketQuotesSync
import com.profpay.domain.market.repository.MarketRepository
import com.profpay.domain.market.repository.TradingInsightsLocalRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MarketSync @Inject constructor(
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tradingInsightsLocalRepository: TradingInsightsLocalRepository,
    private val marketRepository: MarketRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MarketQuotesSync {
    private val changes = MutableStateFlow(0L)
    override val revision = changes.asStateFlow()

    override suspend fun refresh() = withContext(ioDispatcher) {
        launch {
            for (symbol in BinanceSymbol.entries) {
                updateQuote {
                    val rate = marketRepository.getExchangeRate(symbol).getOrThrow().price.toDouble()
                    require(rate.isFinite() && rate > 0)
                    upsertExchangeRate(symbol.symbol, rate)
                }
            }
        }

        launch {
            for (symbol in CoinSymbol.entries) {
                updateQuote {
                    val change = marketRepository.getPriceChange24h(symbol).getOrThrow().percentageChange
                    require(change.isFinite())
                    upsertTradingInsight(symbol.id, change)
                }
            }
        }
        Unit
    }

    private suspend fun updateQuote(save: suspend () -> Unit) {
        try {
            save()
            changes.update { it + 1 }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // До следующего успешного ответа оставляем последнюю котировку в Room.
            Log.w("MarketSync", "Котировка недоступна (${error.javaClass.simpleName})")
        }
    }

    private suspend fun upsertExchangeRate(symbol: String, value: Double) {
        if (exchangeRatesLocalRepository.exists(symbol)) {
            exchangeRatesLocalRepository.update(symbol = symbol, rate = value)
        } else {
            exchangeRatesLocalRepository.insert(ExchangeRateLocal(symbol = symbol, rate = value))
        }
    }

    private suspend fun upsertTradingInsight(symbol: String, priceChange: Double) {
        if (tradingInsightsLocalRepository.exists(symbol)) {
            tradingInsightsLocalRepository.updatePriceChange24h(
                symbol = symbol,
                percentage = priceChange,
            )
        } else {
            tradingInsightsLocalRepository.insert(
                TradingInsightsLocal(
                    symbol = symbol,
                    priceChangePercentage24h = priceChange,
                ),
            )
        }
    }
}
