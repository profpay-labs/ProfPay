package com.profpay.wallet.presentation.viewmodel.wallet
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.common.di.IoDispatcher
import com.profpay.data.transfer.service.HistorySync
import com.profpay.data.transfer.service.TransactionSyncService
import com.profpay.data.transfer.service.WalletHistoryStatus
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.model.CoinSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.market.repository.TradingInsightsLocalRepository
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

@HiltViewModel
class WalletInfoViewModel @Inject constructor(
    private val walletProfileLocalRepository: WalletProfileLocalRepository,
    private val transactionLocalRepository: TransactionLocalRepository,
    private val addressLocalRepository: AddressLocalRepository,
    private val exchangeRatesLocalRepository: ExchangeRatesLocalRepository,
    private val tradingInsightsLocalRepository: TradingInsightsLocalRepository,
    private val history: HistorySync,
    market: MarketSync,
    private val transactionSync: TransactionSyncService,
    private val activeWalletManager: ActiveWalletManager,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ViewModel() {
    val marketRevision = market.revision

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val syncStatus = activeWalletManager.activeWalletIdFlow
        .flatMapLatest { history.status(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WalletHistoryStatus())

    fun dismissPartial(requestId: String) {
        viewModelScope.launch { history.dismissPartial(requestId) }
    }

    fun refreshBalances(): Boolean = history.requestBalanceRefresh(activeWalletManager.activeWalletId)

    private val _walletName = MutableStateFlow<String?>(null)
    val walletName: StateFlow<String?> = _walletName.asStateFlow()

    private val _tokensWithTotalBalance = MutableStateFlow<List<TokenLocal>>(emptyList())
    val tokensWithTotalBalance: StateFlow<List<TokenLocal>> = _tokensWithTotalBalance.asStateFlow()

    private val _totalBalance = MutableStateFlow<BigInteger>(BigInteger.ZERO)
    val totalBalance: StateFlow<BigInteger> = _totalBalance.asStateFlow()

    private val _totalPercentage24h = MutableStateFlow(0.0)
    val totalPercentage24h: StateFlow<Double> = _totalPercentage24h.asStateFlow()

    private val _trxUsdtRate = MutableStateFlow(BigDecimal.ZERO)
    val trxUsdtRate: StateFlow<BigDecimal> = _trxUsdtRate.asStateFlow()

    private val _changes24h = MutableStateFlow<Map<String, Double>>(emptyMap())
    val changes24h = _changes24h.asStateFlow()

    fun syncTransactions() = viewModelScope.launch(ioDispatcher) {
        val walletId = activeWalletManager.activeWalletId
        transactionSync.startSync(walletId)
    }

    fun getWalletNameById() =
        viewModelScope.launch(ioDispatcher) {
            val walletId = activeWalletManager.activeWalletId
            val name = walletProfileLocalRepository.getNameById(walletId)
            _walletName.emit(name)
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val addresses = activeWalletManager.activeWalletIdFlow
        .flatMapLatest(addressLocalRepository::observeAllSotsWithTokens)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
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

    fun loadTokensWithTotalBalance(listAddressWithTokens: List<AddressWithTokensLocal>) =
        viewModelScope.launch(ioDispatcher) {
            if (listAddressWithTokens.isEmpty()) {
                _tokensWithTotalBalance.value = emptyList()
                return@launch
            }

            val tokensWithBalance =
                TokenName.entries.map { token ->
                    val generalAddress =
                        listAddressWithTokens
                            .firstOrNull { address ->
                                address.address.isGeneralAddress &&
                                    address.tokens.any { it.tokenName == token.tokenName }
                            } ?: listAddressWithTokens.first()

                    val totalBalance =
                        listAddressWithTokens
                            .flatMap { it.tokens }
                            .filter { it.tokenName == token.tokenName }
                            .sumOf { it.availableBalance }

                    TokenLocal(
                        addressId = generalAddress.address.id,
                        tokenName = token.tokenName,
                        balance = totalBalance,
                    )
                }

            _tokensWithTotalBalance.emit(tokensWithBalance)
        }

    suspend fun calculateTotalBalance(listTokensWithTotalBalance: List<TokenLocal>) =
        withContext(ioDispatcher) {
            if (listTokensWithTotalBalance.isEmpty()) {
                _totalBalance.value = BigInteger.ZERO
                return@withContext
            }

            try {
                val trxToUsdtRate =
                    exchangeRatesLocalRepository.getRate(BinanceSymbol.TRX_USDT.symbol)

                _trxUsdtRate.value = trxToUsdtRate.toBigDecimal()
                val total =
                    listTokensWithTotalBalance.sumOf { token ->
                        if (token.tokenName == "TRX") {
                            val balanceInSun = token.balance.toTokenAmount()
                            val totalValue = balanceInSun.multiply(trxToUsdtRate.toBigDecimal())
                            totalValue.toSunAmount()
                        } else {
                            token.balance
                        }
                    }

                _totalBalance.value = total
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _trxUsdtRate.value = BigDecimal.ZERO
                Log.e("WalletViewModel", "Failed to calculate total balance", e)
            }
        }

    suspend fun calculateTotalPercentage24h(listTokensWithTotalBalance: List<TokenLocal>) =
        withContext(ioDispatcher) {
            if (listTokensWithTotalBalance.isEmpty()) {
                _totalPercentage24h.value = 0.0
                return@withContext
            }

            try {
                val trxToUsdtRate =
                    exchangeRatesLocalRepository
                        .getRate(BinanceSymbol.TRX_USDT.symbol)
                        .toBigDecimal()

                suspend fun change(symbol: CoinSymbol): Double? {
                    if (!tradingInsightsLocalRepository.exists(symbol.id)) return null
                    return tradingInsightsLocalRepository.getPriceChange24h(symbol.id)
                }

                val usdt = change(CoinSymbol.USDT_TRC20)
                val trx = change(CoinSymbol.TRON)
                _changes24h.value = buildMap {
                    if (usdt != null) put("USDT", usdt)
                    if (trx != null) put("TRX", trx)
                }

                val priceChangeUsdt = usdt ?: 0.0
                val priceChangeTrx = trx ?: 0.0

                val totalValue =
                    listTokensWithTotalBalance.sumOf { token ->
                        when (token.tokenName) {
                            "TRX" -> token.balance.toTokenAmount().multiply(trxToUsdtRate)
                            "USDT" -> token.balance.toBigDecimal()
                            else -> BigDecimal.ZERO
                        }
                    }

                val weightedSum =
                    listTokensWithTotalBalance.sumOf { token ->
                        when (token.tokenName) {
                            "TRX" ->
                                token.balance
                                    .toTokenAmount()
                                    .multiply(trxToUsdtRate)
                                    .multiply(priceChangeTrx.toBigDecimal())
                            "USDT" ->
                                token.balance
                                    .toBigDecimal()
                                    .multiply(priceChangeUsdt.toBigDecimal())
                            else -> BigDecimal.ZERO
                        }
                    }

                val result =
                    if (totalValue.compareTo(BigDecimal.ZERO) == 0) {
                        BigDecimal.ZERO
                    } else {
                        weightedSum.divide(totalValue, 8, RoundingMode.HALF_UP)
                    }

                _totalPercentage24h.value = result.toDouble().coerceIn(-100.0, 100.0)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _changes24h.value = emptyMap()
                Log.e("WalletViewModel", "Failed to calculate 24h percentage", e)
                _totalPercentage24h.value = 0.0
            }
        }
}
