package com.profpay.wallet.presentation.viewmodel.settings

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.wallet.security.DocumentAccessExpired
import com.profpay.wallet.security.WalletDeviceAccess
import com.profpay.wallet.security.WalletDeviceAccess.Document
import com.profpay.wallet.security.WalletDeviceAccess.Session
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.seconds

internal enum class DeviceFeedback {
    LoginAllowed,
    LoginDenied,
    MergeAllowed,
    MergeDenied,
    LoginRecognized,
    DecisionUnconfirmed,
    RecoverySaved,
    RecoveryUnconfirmed,
    RecoveryWriteFailed,
    RecoveryFirstDeviceRequired,
    RecoveryTrustedDeviceRequired,
}

internal data class DevicesState(
    val status: DeviceStatus? = null,
    val busy: Boolean = false,
    val error: Boolean = false,
    val feedback: DeviceFeedback? = null,
    val session: Session? = null,
)

@HiltViewModel
class WalletDevicesViewModel @Inject constructor(
    private val access: WalletDeviceAccess,
    private val lock: AppLockManager,
    private val network: NetworkMonitor,
) : ViewModel() {
    private val requests = Mutex()
    private val mutableState = MutableStateFlow(DevicesState(session = access.currentSession()))
    internal val state = mutableState.asStateFlow()
    internal val locked = lock.isLocked

    init {
        viewModelScope.launch {
            access.sessions.collect { resetForCurrentSession() }
        }
    }

    // Запускается только для открытого приложения. Доставка push от этого цикла не зависит.
    internal suspend fun observe() {
        combine(access.sessions, network.isConnected, ::Pair).distinctUntilChanged().collectLatest { (session, online) ->
            resetForCurrentSession()
            if (session == null || !access.isCurrent(session)) return@collectLatest

            if (!online) {
                mutableState.update { it.copy(error = true) }
                return@collectLatest
            }

            while (currentCoroutineContext().isActive) {
                fetch(session)
                delay(60.seconds)
            }
        }
    }

    internal fun refresh(acknowledge: String? = null, session: Session? = access.currentSession()) {
        resetForCurrentSession()
        if (session == null || !access.isCurrent(session) || state.value.busy) return

        viewModelScope.launch { fetch(session, acknowledge) }
    }

    internal fun documentLaunched(session: Session?): Document? {
        val wallet = state.value.status?.wallet ?: return null
        if (session == null || state.value.session != session || state.value.busy) return null

        return access.prepareDocument(session, wallet, SystemClock.elapsedRealtime())
    }

    internal fun documentReturned(document: Document) = access.documentReturned(document)

    internal fun documentCancelled(document: Document) = access.cancelDocument(document)

    internal suspend fun awaitDocumentSession(document: Document): Session? = try {
        access.awaitDocumentSession(document)
    } catch (_: DocumentAccessExpired) {
        null
    }

    internal fun saveRecoveryFile(
        session: Session,
        document: Document,
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ) {
        val job = viewModelScope.launch {
            requests.withLock {
                resetForCurrentSession()
                if (!access.isCurrent(session)) return@withLock

                val shown = state.value.status ?: return@withLock
                mutableState.update { it.copy(busy = true, error = false) }
                try {
                    val result = access.register(session, document, shown, resolver, uri, password)
                    val feedback = if (result.confirmed) DeviceFeedback.RecoverySaved else DeviceFeedback.RecoveryUnconfirmed
                    publish(session, result, feedback)
                } catch (_: WalletDeviceAccess.SessionEnded) {
                    resetForCurrentSession()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    showFailure(session, recoveryFailure(failure))
                } finally {
                    finish(session)
                }
            }
        }

        job.invokeOnCompletion { password.fill('\u0000') }
    }

    internal fun dismissFeedback(session: Session?) {
        if (session != null && access.isCurrent(session)) {
            mutableState.update { it.copy(feedback = null) }
        }
    }

    internal fun decideDevice(session: Session?, request: PendingProfileDevice, approve: Boolean) {
        resetForCurrentSession()
        val shown = state.value.status ?: return
        if (session == null || !access.isCurrent(session) || state.value.busy || !access.canDecide(shown, request, approve)) {
            return
        }

        mutableState.update { it.copy(busy = true, error = false) }
        viewModelScope.launch {
            try {
                requests.withLock {
                    val result = access.decide(session, shown, request, approve)
                    val feedback = when {
                        !result.confirmed -> DeviceFeedback.DecisionUnconfirmed
                        request.mergeToken != null && approve -> DeviceFeedback.MergeAllowed
                        request.mergeToken != null -> DeviceFeedback.MergeDenied
                        approve -> DeviceFeedback.LoginAllowed
                        else -> DeviceFeedback.LoginDenied
                    }

                    publish(session, result, feedback)
                }
            } catch (_: WalletDeviceAccess.SessionEnded) {
                resetForCurrentSession()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                showFailure(session, DeviceFeedback.DecisionUnconfirmed)
            } finally {
                finish(session)
            }
        }
    }

    private suspend fun fetch(session: Session, acknowledge: String? = null) = requests.withLock {
        resetForCurrentSession()
        if (!access.isCurrent(session) || state.value.busy) return@withLock

        mutableState.update { it.copy(busy = true, error = false) }
        try {
            val response = access.load(session, state.value.status, acknowledge) ?: return@withLock

            if (access.isCurrent(session)) {
                mutableState.update { current ->
                    val feedback = when {
                        acknowledge == null -> current.feedback
                        response.alerts.none { it.id == acknowledge } -> DeviceFeedback.LoginRecognized
                        else -> DeviceFeedback.DecisionUnconfirmed
                    }

                    current.copy(status = response, feedback = feedback)
                }
            }
        } catch (_: WalletDeviceAccess.SessionEnded) {
            resetForCurrentSession()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            val feedback = if (acknowledge != null) DeviceFeedback.DecisionUnconfirmed else state.value.feedback
            showFailure(session, feedback)
        } finally {
            finish(session)
        }
    }

    private fun publish(session: Session, result: WalletDeviceAccess.Update, feedback: DeviceFeedback) {
        if (access.isCurrent(session)) {
            mutableState.update { it.copy(status = result.status, error = !result.refreshed, feedback = feedback) }
        }
    }

    private fun showFailure(session: Session, feedback: DeviceFeedback?) {
        if (access.isCurrent(session)) mutableState.update { it.copy(error = true, feedback = feedback) }
    }

    private fun finish(session: Session) {
        if (access.isCurrent(session)) mutableState.update { it.copy(busy = false) }
    }

    private fun resetForCurrentSession() {
        val session = access.currentSession()
        mutableState.update { if (it.session == session) it else DevicesState(session = session) }
    }

    private fun recoveryFailure(failure: Exception): DeviceFeedback = when ((failure as? ApiException)?.errorCode) {
        "PROFILE_FIRST_DEVICE_REQUIRED" -> DeviceFeedback.RecoveryFirstDeviceRequired
        "PROFILE_DEVICE_REQUIRED" -> DeviceFeedback.RecoveryTrustedDeviceRequired
        else -> DeviceFeedback.RecoveryWriteFailed
    }
}
