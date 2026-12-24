package com.profpay.data.transfer.service

import android.util.Log
import com.profpay.core.database.entities.wallet.BalanceRefresh
import com.profpay.core.network.auth.WalletAuthProvider
import com.profpay.core.network.auth.WalletRequestAuthorizationRejected
import com.profpay.core.network.client.RetrofitFactory
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.qualifier.AuthenticatedClient
import com.profpay.core.network.qualifier.BaseUrl
import com.profpay.core.tron.network.TronUnavailableException
import com.profpay.data.transfer.api.HistoryApi
import com.profpay.data.transfer.api.HistoryPage
import com.profpay.data.transfer.api.HistoryRequest
import com.profpay.data.transfer.api.ReserveAccess
import com.profpay.domain.transfer.model.SyncFreshness
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import retrofit2.HttpException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

@Singleton
class HistorySync @Inject internal constructor(
    factory: RetrofitFactory,
    @AuthenticatedClient client: OkHttpClient,
    @BaseUrl baseUrl: String,
    private val auth: WalletAuthProvider,
    private val store: HistoryStore,
    private val addresses: AddressLocalRepository,
    private val balanceRefresh: BalanceRefreshSync,
    private val recovery: TransferRecovery,
    private val activation: SotActivation,
    private val wallets: WalletCreationRepository,
    private val profiles: ProfileLocalRepository,
    private val rpcHistory: TransactionSyncService,
) : WalletHistorySync {
    private val api = factory.createAuthenticatedApi(HistoryApi::class.java)
    private val sockets = client.newBuilder().pingInterval(30, TimeUnit.SECONDS).build()
    private val request = Request.Builder().url("${baseUrl}transfers/updates").build()
    private val refreshWallet = MutableStateFlow<Long?>(null)

    override val reserveAddress: Flow<String?> get() = store.sync.observeCentral().distinctUntilChanged()

    override fun status(walletId: Long): Flow<WalletHistoryStatus> = combine(
        store.sync.observe(walletId),
        store.attempts.partial(walletId),
        refreshWallet,
        reserveAddress,
    ) { state, attempt, requestedWallet, reserve ->
        val reserveStatus = reserve?.let { address ->
            if (state?.reserveAddress == address) {
                SyncFreshness(state.reserveLastSuccessAt, state.reserveUnavailable)
            } else {
                SyncFreshness()
            }
        }

        WalletHistoryStatus(
            history = SyncFreshness(state?.lastSuccessAt, state?.unavailable ?: false),
            balances = SyncFreshness(state?.balanceLastSuccessAt, state?.balanceUnavailable ?: false),
            reserve = reserveStatus,
            partial = attempt?.outcome?.let(TransferOutcome::valueOf),
            requestId = attempt?.requestId,
            refreshing = requestedWallet == walletId,
        )
    }

    override fun requestBalanceRefresh(walletId: Long): Boolean {
        if (walletId <= 0 || auth.getWalletAddress() == null) return false

        return refreshWallet.getAndUpdate { walletId } != walletId
    }

    override suspend fun dismissPartial(requestId: String) = store.attempts.dismiss(requestId)

    override suspend fun observe(
        walletId: Long,
        autoAmlSince: () -> Long?,
        onAutomaticAmlQueued: () -> Unit,
    ): Unit = coroutineScope {
        val fallback = rpcHistory.forWallet(walletId)
        val outage = MutableStateFlow<HistoryOutage?>(null)
        launch { retryFallback(fallback, outage) }

        var initialBalancesPending = true
        walletUpdates(walletId).collect {
            val manual = refreshWallet.value == walletId
            val owner = auth.getWalletAddress() ?: auth.awaitWalletAddress(walletId)

            try {
                if (owner == null || addresses.getGeneralAddressByWalletId(walletId) != owner) return@collect

                val balancesQueued = enqueueBalancesIfNeeded(
                    initialBalancesPending || manual, owner, walletId,
                ) == SyncResult.Complete
                initialBalancesPending = initialBalancesPending && !balancesQueued

                synchronizeWallet(walletId, owner, balancesQueued, outage, autoAmlSince, onAutomaticAmlQueued)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("HistorySync", "Синхронизация отложена (" + e.javaClass.simpleName + ")")
            } finally {
                if (manual) refreshWallet.compareAndSet(walletId, null)
            }
        }
    }

    private fun walletUpdates(walletId: Long): Flow<Unit> {
        val periodic = flow {
            while (currentCoroutineContext().isActive) {
                emit(Unit)
                delay(60_000.milliseconds)
            }
        }
        // Сигналы могут объединяться. Сам запрос остаётся до конца прохода по всем адресам.
        val pulls = refreshWallet.filter { it == walletId }.map { Unit }

        return merge(periodic, updates(), pulls).conflate()
    }

    private suspend fun enqueueBalancesIfNeeded(required: Boolean, owner: String, walletId: Long): SyncResult {
        if (!required) return SyncResult.Complete

        return runPhase("Очередь балансов") { store.requestBalances(owner, walletId) }
    }

    private suspend fun synchronizeWallet(
        walletId: Long,
        owner: String,
        balancesQueued: Boolean,
        outage: MutableStateFlow<HistoryOutage?>,
        autoAmlSince: () -> Long?,
        onAutomaticAmlQueued: () -> Unit,
    ) {
        val reconciled = runPhase("Статус переводов") { check(recovery.reconcile(owner)) }
        val history = synchronizeSources(walletId, owner, autoAmlSince, onAutomaticAmlQueued)
            ?: return
        outage.value = history.outage(owner)

        if (!synchronizeBalances(owner, history, balancesQueued)) return

        if (reconciled == SyncResult.Complete && history.settled &&
            store.sync.central() == history.reserveAddress
        ) {
            activation.resume()
        }
    }

    private suspend fun retryFallback(fallback: TransactionSyncService.Session, outages: Flow<HistoryOutage?>) {
        outages.collectLatest { request ->
            if (request == null) {
                fallback.reset()
                return@collectLatest
            }

            while (currentCoroutineContext().isActive) {
                var next = 1.minutes
                runPhase("Резервная история TRON") {
                    next = fallback.refresh(request.walletUnavailable, request.reserveAddress) {
                        isCurrent(request.owner) &&
                            (request.reserveAddress == null || store.sync.central() == request.reserveAddress)
                    }
                }

                delay(next)
            }
        }
    }

    private suspend fun synchronizeSources(
        walletId: Long,
        owner: String,
        autoAmlSince: () -> Long?,
        onAutomaticAmlQueued: () -> Unit,
    ): HistorySources? {
        val wallet = runPhase("История") {
            synchronizeHistory(walletId, owner, autoAmlSince, onAutomaticAmlQueued)
        }
        if (!isCurrent(owner)) return null
        store.recordHistory(owner, wallet == SyncResult.Complete)

        val reserveAddress = store.sync.central()
        val reserve = reserveAddress?.let { address ->
            runPhase("История Системного TRX") { synchronizeReserve(owner, address) }
        }
        if (!isCurrent(owner)) return null

        return HistorySources(wallet, reserveAddress, reserve)
    }

    private suspend fun synchronizeBalances(owner: String, history: HistorySources, queued: Boolean): Boolean {
        val reserve = history.reserveAddress
        val balances = runPhase("Балансы") {
            val probe = BalanceRefresh(owner, owner, if (owner == reserve) "USDT" else "TRX")
            refreshBalances(owner, probe) { store.sync.pendingWalletBalances(owner, reserve) }
        }
        if (!isCurrent(owner)) return false
        store.recordBalances(owner, queued && balances == SyncResult.Complete)

        if (reserve == null) return true

        val reserveBalance = if (balances == SyncResult.TronUnavailable) {
            balances
        } else {
            runPhase("Баланс Системного TRX") {
                refreshBalances(owner, BalanceRefresh(reserve, reserve, "TRX")) {
                    store.sync.pendingReserveBalance(owner, reserve)
                }
            }
        }
        if (!isCurrent(owner)) return false

        val successful = history.reserve == SyncResult.Complete && reserveBalance == SyncResult.Complete
        store.recordReserve(owner, reserve, successful)
        return true
    }

    private data class HistorySources(
        val wallet: SyncResult,
        val reserveAddress: String?,
        val reserve: SyncResult?,
    ) {
        val settled: Boolean
            get() = wallet == SyncResult.Complete && (reserve == null || reserve == SyncResult.Complete)

        fun outage(owner: String): HistoryOutage? {
            val walletUnavailable = wallet == SyncResult.ServerUnavailable
            val reserveUnavailable = reserveAddress?.takeIf { reserve == SyncResult.ServerUnavailable }
            if (!walletUnavailable && reserveUnavailable == null) return null

            return HistoryOutage(owner, walletUnavailable, reserveUnavailable)
        }
    }

    private data class HistoryOutage(val owner: String, val walletUnavailable: Boolean, val reserveAddress: String?)

    private enum class SyncResult { Complete, ServerUnavailable, TronUnavailable, Failed }

    private suspend fun runPhase(name: String, action: suspend () -> Unit): SyncResult {
        return try {
            action()
            SyncResult.Complete
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w("HistorySync", "$name: обновление отложено (${error.javaClass.simpleName})")
            when (error) {
                is HistoryApiUnavailable -> SyncResult.ServerUnavailable
                is TronUnavailableException -> SyncResult.TronUnavailable
                else -> SyncResult.Failed
            }
        }
    }

    private suspend fun isCurrent(owner: String): Boolean {
        currentCoroutineContext().ensureActive()
        return auth.getWalletAddress() == owner
    }

    private suspend fun synchronizeHistory(
        walletId: Long,
        address: String,
        autoAmlSince: () -> Long?,
        onAutomaticAmlQueued: () -> Unit,
    ) {
        // При первом чтении история может содержать переводы до импорта кошелька.
        val initialized = store.sync.load(address)?.lastSuccessAt != null
        autoAmlSince()
        var after = store.position(address)
        do {
            val page = fetchPage(HistoryRequest(after))
            check(isCurrent(address))
            page.validate(address, after)

            // Добавляем адрес до сохранения курсора, даже если на странице пока нет переводов.
            page.derivedIndices?.let { indices ->
                wallets.synchronizeCells(walletId, address, indices)
            }

            val queued = store.save(address, after, page, walletId.takeIf { initialized }, autoAmlSince)
            if (queued) runPhase("Запуск авто-AML") { onAutomaticAmlQueued() }

            after = page.transfers.lastOrNull()?.id ?: after
        } while (page.hasMore)
    }

    private class HistoryApiUnavailable(cause: Exception) : IOException(cause)

    private suspend fun fetchPage(request: HistoryRequest): HistoryPage {
        return try {
            api.page(request)
        } catch (error: Exception) {
            currentCoroutineContext().ensureActive()

            // Запасной источник нужен при сбое API, а не при смене сессии или ошибке в Room.
            when (error) {
                is WalletRequestAuthorizationRejected -> throw error
                is IOException -> throw HistoryApiUnavailable(error)
                is HttpException -> if (error.code() >= 500) throw HistoryApiUnavailable(error)
                is ApiException -> if ((error.httpCode ?: 0) >= 500) throw HistoryApiUnavailable(error)
            }

            throw error
        }
    }

    // У резерва собственный курсор. Импорт файла не должен пропустить операции до импорта
    // или повторно загрузить всю историю кошелька.
    private suspend fun synchronizeReserve(owner: String, address: String) {
        val reserve = ReserveAccess(address, profiles.getAppId(), checkNotNull(profiles.getDeviceToken()))
        var after = store.position(address)

        do {
            val page = fetchPage(HistoryRequest(after, reserve = reserve))
            check(isCurrent(owner) && store.sync.central() == address)
            check(page.address == address)

            store.save(address, after, page)
            after = page.transfers.lastOrNull()?.id ?: after
        } while (page.hasMore)
    }

    private suspend fun refreshBalances(
        owner: String,
        probe: BalanceRefresh,
        pending: suspend () -> List<BalanceRefresh>,
    ) {
        var targets = pending()
        if (targets.isEmpty()) {
            store.sync.enqueue(listOf(probe))
            targets = pending()
        }
        check(targets.isNotEmpty())

        var complete = true
        for (target in targets) {
            if (!isCurrent(owner)) return
            if (!balanceRefresh.refresh(target) { isCurrent(owner) }) complete = false
        }

        check(complete)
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
        delay((1000L shl attempt.coerceAtMost(6).toInt()).milliseconds)
        true
    }
}
