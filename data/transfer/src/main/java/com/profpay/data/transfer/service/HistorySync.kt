package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.network.qualifier.AuthenticatedClient
import com.profpay.core.network.qualifier.BaseUrl
import com.profpay.core.tron.Tron
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.api.HistoryApi
import com.profpay.data.transfer.api.HistoryRequest
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.HttpException

data class WalletHistoryStatus(
    val lastSuccessAt: Long? = null,
    val unavailable: Boolean = false,
    val partial: TransferOutcome? = null,
    val requestId: String? = null,
    val refreshing: Boolean = false,
)

@Singleton
class HistorySync @Inject internal constructor(
    factory: RetrofitFactory,
    @AuthenticatedClient client: OkHttpClient,
    @BaseUrl baseUrl: String,
    private val auth: WalletAuthProvider,
    private val store: HistoryStore,
    private val addresses: AddressLocalRepository,
    private val tron: Tron,
    private val recovery: TransferRecovery,
    private val network: NetworkMonitor,
) {
    private val api = factory.createAuthenticatedApi(HistoryApi::class.java)
    private val sockets = client.newBuilder().pingInterval(30, TimeUnit.SECONDS).build()
    private val request = Request.Builder().url("${baseUrl}transfers/updates").build()
    private val refreshWallet = MutableStateFlow<Long?>(null)

    fun status(walletId: Long): Flow<WalletHistoryStatus> = combine(
        store.sync.observe(walletId),
        store.attempts.partial(walletId),
        refreshWallet,
    ) { state, attempt, requestedWallet ->
        WalletHistoryStatus(
            state?.lastSuccessAt, state?.unavailable ?: false,
            attempt?.outcome?.let(TransferOutcome::valueOf), attempt?.requestId,
            refreshing = requestedWallet == walletId,
        )
    }

    fun requestBalanceRefresh(walletId: Long): Boolean {
        if (walletId <= 0 || auth.getWalletAddress() == null) return false

        return refreshWallet.getAndUpdate { walletId } != walletId
    }

    suspend fun dismissPartial(requestId: String) = store.attempts.dismiss(requestId)

    suspend fun observe(walletId: Long) {
        var initial = true
        val periodic = flow {
            while (currentCoroutineContext().isActive) {
                emit(Unit)
                delay(60_000)
            }
        }
        // Сигналы могут объединяться. Сам запрос остаётся до конца прохода по всем адресам.
        val pulls = refreshWallet.filter { it == walletId }.map { Unit }
        merge(periodic, updates(), pulls).conflate().collect {
            val manual = refreshWallet.value == walletId
            val owner = auth.getWalletAddress() ?: auth.awaitWalletAddress(walletId)

            try {
                if (owner == null || addresses.getGeneralAddressByWalletId(walletId) != owner) return@collect

                if (initial || manual) {
                    store.requestBalances(owner, walletId)
                    initial = false
                }

                val historyReady = synchronize(owner)
                if (auth.getWalletAddress() != owner) return@collect

                // Даже при недоступности API завершаем задания, оставшиеся после перезапуска.
                refreshBalances(owner)
                if (auth.getWalletAddress() == owner) store.finish(owner, historyReady)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HistorySync", "Синхронизация отложена (" + e.javaClass.simpleName + ")")
                if (owner != null && auth.getWalletAddress() == owner) store.finish(owner, false)
            } finally {
                if (manual) refreshWallet.compareAndSet(walletId, null)
            }
        }
    }

    private suspend fun synchronize(address: String): Boolean {
        return try {
            val statusesAvailable = recovery.reconcile(address)
            var after = store.position(address)
            do {
                val page = api.page(HistoryRequest(after))
                network.serverUnavailable(false)
                check(auth.getWalletAddress() == address)
                store.save(address, after, page)
                after = page.transfers.lastOrNull()?.id ?: after
            } while (page.hasMore)
            statusesAvailable
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            if (e is IOException || e is HttpException && e.code() >= 500 ||
                e is ApiException && (e.httpCode ?: 0) >= 500
            ) {
                network.serverUnavailable(true)
            }
            Log.w("HistorySync", "История недоступна (" + e.javaClass.simpleName + ")")
            false
        }
    }

    private suspend fun refreshBalances(owner: String) {
        // Без новых переводов достаточно проверить доступность ноды на основном адресе.
        if (store.sync.pending(owner).isEmpty()) {
            store.sync.enqueue(listOf(BalanceRefresh(owner, owner, "TRX")))
        }
        var reachedNode = false
        for (target in store.sync.pending(owner)) {
            if (auth.getWalletAddress() != owner) return
            val balance = try {
                if (target.token == "USDT") {
                    tron.addressUtilities.getUsdtBalance(target.address)
                } else {
                    tron.addressUtilities.getTrxBalance(target.address)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HistorySync", "Баланс не обновлён (" + e.javaClass.simpleName + ")")
                if (e is TronUnavailableException) {
                    network.tronUnavailable(true)
                    return
                }
                continue
            }
            if (auth.getWalletAddress() != owner) return
            currentCoroutineContext().ensureActive()
            reachedNode = true
            store.sync.complete(target, balance)
        }
        if (reachedNode) network.tronUnavailable(false)
    }

    private fun updates(): Flow<Unit> = callbackFlow {
        val socket = sockets.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                trySend(Unit)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text == "changed") trySend(Unit)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, null)
                close(IOException("History socket closed"))
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                close(IOException("History socket unavailable", t))
            }
        })
        awaitClose { socket.cancel() }
    }.retryWhen { cause, attempt ->
        if (cause !is IOException) return@retryWhen false
        delay(1000L shl attempt.coerceAtMost(6).toInt())
        true
    }
}
