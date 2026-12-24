package com.profpay.domain.user.usecase

import com.profpay.domain.user.exception.ProfileDeviceAccessDenied
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.domain.user.repository.ProfileDeviceAccess
import com.profpay.domain.user.repository.ProfileProtectionRepository
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

fun interface ProfileDeviceWalletAccess {
    suspend fun authorize(walletId: Long, isCurrent: () -> Boolean): ProfileDeviceAccess?
}

class ProfileDeviceOperations @Inject constructor(
    private val devices: ProfileProtectionRepository,
    private val wallets: ProfileDeviceWalletAccess,
) {
    class Session(val walletId: Long, val invalidations: Flow<Unit>, val isCurrent: () -> Boolean)
    class SessionEnded : Exception()
    data class Update(val status: DeviceStatus, val confirmed: Boolean, val refreshed: Boolean)

    suspend fun load(
        session: Session,
        shown: DeviceStatus?,
        acknowledge: String?,
    ): DeviceStatus? = authorized(session) { access ->
        if (acknowledge != null && (shown?.wallet != access.wallet || shown.alerts.none { it.id == acknowledge })) {
            return@authorized null
        }

        loadStatus(access, acknowledge)
    }

    fun canDecide(status: DeviceStatus, request: PendingProfileDevice, approve: Boolean): Boolean {
        // Запрос мог измениться между показом карточки и завершением свайпа.
        if (status.pendingDevices.singleOrNull { it.id == request.id } != request) return false

        return !approve || request.mergeToken == null || !request.mergeTarget.isNullOrBlank()
    }

    suspend fun decide(
        session: Session,
        shown: DeviceStatus,
        request: PendingProfileDevice,
        approve: Boolean,
    ): Update = authorized(session, expectedWallet = shown.wallet) { access ->
        check(canDecide(shown, request, approve))

        update(access, shown) {
            val protection = devices.decideDevice(access, request.id, approve, request.mergeToken)
            shown.copy(protection = protection, pendingDevices = shown.pendingDevices.filterNot { it.id == request.id })
        }
    }

    suspend fun register(
        session: Session,
        shown: DeviceStatus,
        createRecoveryCode: suspend (() -> Unit) -> String,
    ): Update = authorized(session, expectedWallet = shown.wallet) { access ->
        val code = createRecoveryCode { requireCurrent(access) }
        requireCurrent(access)

        update(access, shown) {
            val protection = devices.setRecoveryFile(access, code)
            check(protection.enabled && protection.hasRecoveryFile)
            shown.copy(protection = protection)
        }
    }

    private suspend fun update(
        access: ProfileDeviceAccess,
        fallback: DeviceStatus,
        mutate: suspend () -> DeviceStatus,
    ): Update {
        var confirmed = true
        val latest = try {
            mutate()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            requireCurrent(access)
            if (failure is ProfileDeviceAccessDenied) throw failure

            confirmed = false
            fallback
        }

        // Пустой список запросов и наличие резервного файла не доказывают исход именно этой операции.
        requireCurrent(access)
        val refreshed = try {
            loadStatus(access)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            requireCurrent(access)
            null
        }

        return Update(refreshed ?: latest, confirmed, refreshed != null)
    }

    private suspend fun loadStatus(access: ProfileDeviceAccess, acknowledge: String? = null): DeviceStatus {
        val status = devices.load(access, acknowledge)
        check(status.wallet == access.wallet && status.devices.count { it.current } == 1)

        return status
    }

    private suspend fun <T> authorized(
        session: Session,
        expectedWallet: String? = null,
        action: suspend (ProfileDeviceAccess) -> T,
    ): T = coroutineScope {
        if (!session.isCurrent()) throw SessionEnded()

        val invalidation = launch(start = CoroutineStart.UNDISPATCHED) {
            if (session.invalidations.firstOrNull() != null) throw SessionEnded()
        }

        try {
            val access = wallets.authorize(session.walletId, session.isCurrent) ?: throw SessionEnded()
            if (expectedWallet != null && access.wallet != expectedWallet) throw SessionEnded()

            requireCurrent(access)

            action(access).also { requireCurrent(access) }
        } finally {
            invalidation.cancel()
        }
    }

    private fun requireCurrent(access: ProfileDeviceAccess) {
        if (!access.isCurrent()) throw SessionEnded()
    }
}
