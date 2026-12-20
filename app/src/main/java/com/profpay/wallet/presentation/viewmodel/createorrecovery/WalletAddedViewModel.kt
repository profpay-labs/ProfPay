package com.profpay.wallet.presentation.viewmodel.createorrecovery

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.lock.AppLockManager
import com.profpay.domain.user.exception.UserError
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.exception.WalletError
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.wallet.initializer.DeviceUnavailable
import com.profpay.wallet.security.ProfileRecoveryFile
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import io.sentry.SentryLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface WalletCreationState {
    data object Ready : WalletCreationState

    data object Saving : WalletCreationState

    data object Cancelled : WalletCreationState

    class MergeRequired(
        val address: String,
        val offer: ProfileMergeOffer
    ) : WalletCreationState

    data class Saved(
        val needsSelection: Boolean,
        val offerRecoveryFile: Boolean = false,
    ) : WalletCreationState

    // У каждой попытки свой ползунок, даже если подряд пришли одинаковые ошибки.
    class Failed(
        val title: String,
        val message: String,
        val retryable: Boolean = false,
        val profileAdmission: RestoreAdmission? = null,
        val allowRecoveryFile: Boolean = true,
        val mergeApproval: Boolean = false,
        val filePickerFailed: Boolean = false,
    ) : WalletCreationState {
        val canOpenRecoveryFile: Boolean
            get() = retryable && allowRecoveryFile && profileAdmission != null && profileAdmission != RestoreAdmission.Denied
    }
}

@HiltViewModel
class WalletAddedViewModel @Inject constructor(
    private val registration: WalletEnrollment,
    private val walletCreationRepository: WalletCreationRepository,
    private val activeWallets: ActiveWalletManager,
    private val recoveryFile: ProfileRecoveryFile,
    private val lock: AppLockManager,
) : ViewModel() {

    // У создания и восстановления свои записи в стеке навигации и свои экземпляры ViewModel.
    private val _creation = MutableStateFlow<WalletCreationState>(WalletCreationState.Ready)
    val creation = _creation.asStateFlow()

    private var verified: Pair<String, UserProfile>? = null

    // Живёт только до выхода с экрана. Повторный запрос после одобрения подписывает то же предложение.
    private var approvedMerge: WalletCreationState.MergeRequired? = null

    fun onWalletCreatedClicked(walletData: GeneratedWalletData) = viewModelScope.launch {
        val previous = _creation.value
        if (previous != WalletCreationState.Ready && previous !is WalletCreationState.Failed) return@launch
        if (!_creation.compareAndSet(previous, WalletCreationState.Saving)) return@launch

        try {
            val id = save(walletData.toWalletAddressesData(), importing = false, owner = null)
            _creation.value = WalletCreationState.Saved(needsSelection = !activateIfNeeded(id))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            _creation.value = e.toCreationFailure()
            // Текст исключения может содержать идентификатор устройства или ответ сервера.
            Sentry.captureMessage("Wallet creation failed (${e.javaClass.simpleName})", SentryLevel.ERROR)
        }
    }

    fun onWalletRecoveryClicked(
        recovery: RecoveryResult.Success,
    ) = attemptRecovery(recovery)

    internal fun confirmMerge(
        recovery: RecoveryResult.Success.Import,
        offer: WalletCreationState.MergeRequired,
    ) = attemptRecovery(recovery, consent = offer)

    internal fun cancelRecovery() {
        val current = _creation.value
        if (current == WalletCreationState.Saving || current is WalletCreationState.Saved) return

        approvedMerge = null
        verified = null
        _creation.value = WalletCreationState.Cancelled
    }

    internal fun restoreFromFile(
        recovery: RecoveryResult.Success,
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ) = attemptRecovery(recovery, clear = { password.fill('\u0000') }) {
        if (lock.requiresUnlock()) lock.isLocked.first { !it }
        recoveryFile.open(resolver, uri, password)
    }

    internal fun documentLaunched() = lock.documentLaunched(SystemClock.elapsedRealtime())

    internal fun documentReturned() = lock.documentReturned()

    internal fun documentUnavailable() {
        lock.cancelDocumentReturn()

        val failure = _creation.value as? WalletCreationState.Failed ?: return
        if (!failure.canOpenRecoveryFile) return

        _creation.value = WalletCreationState.Failed(
            "Файл недоступен", "Не удалось открыть системный выбор файла.",
            retryable = true,
            profileAdmission = failure.profileAdmission,
            allowRecoveryFile = failure.allowRecoveryFile,
            mergeApproval = failure.mergeApproval,
            filePickerFailed = true,
        )
    }

    private fun attemptRecovery(
        recovery: RecoveryResult.Success,
        consent: WalletCreationState.MergeRequired? = null,
        clear: () -> Unit = {},
        openFile: (suspend () -> String)? = null,
    ) = viewModelScope.launch {
        val previous = _creation.value
        val failure = previous as? WalletCreationState.Failed
        val retry = failure?.retryable == true && failure.profileAdmission != RestoreAdmission.Denied

        val incoming = recovery as? RecoveryResult.Success.Import
        val root = incoming
            ?.addressData
            ?.addresses
            ?.singleOrNull { it.derivationIndex == 0 }
            ?.address

        val allowed = when {
            consent != null -> previous === consent && consent.address == root
            previous is WalletCreationState.MergeRequired -> false
            approvedMerge != null && approvedMerge?.address != root -> false
            openFile != null -> failure?.canOpenRecoveryFile == true
            else -> previous == WalletCreationState.Ready || retry
        }

        if (!allowed || !_creation.compareAndSet(previous, WalletCreationState.Saving)) {
            clear()
            return@launch
        }

        if (consent != null) approvedMerge = consent

        val merge = approvedMerge?.takeIf { it.address == root }

        try {
            val recoveryCode = openFile?.invoke()

            val id = when (recovery) {
                is RecoveryResult.Success.Local -> {
                    // Привязка устройства и учётная запись остальных кошельков остаются прежними.
                    walletCreationRepository.restoreDeletedWallet(recovery)
                    recovery.walletId
                }

                is RecoveryResult.Success.Import -> save(
                    recovery.addressData.toWalletAddressesData(),
                    importing = true,
                    owner = recovery.userId,
                    recoveryCode = recoveryCode,
                    mergeToken = merge?.offer?.token,
                )
            }

            val offer = merge?.offer
            _creation.value = WalletCreationState.Saved(
                needsSelection = !activateIfNeeded(id),
                offerRecoveryFile = offer != null && offer.protectedAfterMerge && !offer.keepsRecoveryFile,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (required: ProfileMergeRequired) {
            approvedMerge = null
            _creation.value = WalletCreationState.MergeRequired(checkNotNull(root), required.offer)
        } catch (approval: ProfileAccessRequired) {
            val message = when (approval.admission) {
                RestoreAdmission.Waiting -> when {
                    merge != null ->
                        "На доверенном телефоне другого профиля откройте «Настройки» → «Безопасность» → «Активные устройства»."
                    failure?.profileAdmission != null -> "Вход ещё не подтверждён. Проверьте запрос на доверенном телефоне."
                    else -> "Разрешите вход в ProfPay и вернитесь на этот телефон."
                }

                RestoreAdmission.Denied -> if (merge == null) {
                    "На доверенном телефоне отклонили запрос. Кошелёк не добавлен. Повторите восстановление позже."
                } else {
                    "Кошелёк не импортирован. Оба профиля остались без изменений."
                }

                RestoreAdmission.InvalidRecoveryFile -> "Файл отозван, уже использован или выдан для другого профиля."
                RestoreAdmission.Allowed -> error("Unexpected restore admission")
            }

            _creation.value = WalletCreationState.Failed(
                title = when {
                    merge == null && approval.admission == RestoreAdmission.Denied -> "Вход отклонён"
                    merge == null && approval.admission == RestoreAdmission.Waiting -> "Подтвердите вход"
                    approval.admission == RestoreAdmission.Waiting -> "Подтвердите объединение"
                    approval.admission == RestoreAdmission.Denied -> "Объединение отклонено"
                    else -> "Файл не подошёл"
                },
                message = message,
                retryable = approval.admission != RestoreAdmission.Denied,
                profileAdmission = approval.admission,
                allowRecoveryFile = merge?.offer?.hasRecoveryFile ?: true,
                mergeApproval = merge != null,
            )
        } catch (_: DeviceUnavailable) {
            _creation.value = WalletCreationState.Failed(
                title = "Устройство не готово",
                message = "Не удалось получить токен уведомлений. Проверьте соединение и повторите попытку.",
                retryable = true,
            )
        } catch (error: Exception) {
            _creation.value = when ((error as? ApiException)?.errorCode) {
                "PROFILE_TELEGRAM_CONFLICT" -> WalletCreationState.Failed(
                    "Разные аккаунты Telegram",
                    "К профилям привязаны разные аккаунты Telegram. Импорт отменён.",
                )
                "PROFILE_FIRST_DEVICE_REQUIRED" -> WalletCreationState.Failed(
                    "Требуется первое устройство",
                    "Начните объединение на первом телефоне текущего профиля.",
                )
                "PROFILE_MERGE_CONFLICT", "PROFILE_MERGE_UNAVAILABLE", "PROFILE_OTHER_OWNER" ->
                    WalletCreationState.Failed("Объединение недоступно", "Не удалось объединить профили. Импорт отменён.")
                else -> when {
                    openFile != null -> WalletCreationState.Failed(
                        "Не удалось восстановить профиль",
                        "Проверьте пароль, резервный файл и подключение к сети.",
                        retryable = true,
                        profileAdmission = RestoreAdmission.InvalidRecoveryFile,
                        mergeApproval = merge != null,
                    )
                    merge != null || (root != null && verified?.first == root) -> WalletCreationState.Failed(
                        "Импорт не завершён",
                        "Повторите проверку, чтобы завершить импорт этого кошелька.",
                        retryable = true,
                    )
                    else -> WalletCreationState.Failed(
                        "Не удалось восстановить кошелёк",
                        "Вернитесь к вводу seed-фразы и повторите попытку.",
                    )
                }
            }
        } finally {
            clear()
        }
    }

    private suspend fun activateIfNeeded(id: Long): Boolean {
        // После удаления последнего кошелька ранее выбранного профиля уже нет.
        return try {
            if (activeWallets.hasActiveWallet()) return true

            activeWallets.setActiveWallet(id)
            activeWallets.activeWalletIdFlow.first { it == id }

            true
        } catch (_: IOException) {
            false
        }
    }

    private suspend fun save(
        data: WalletAddressesData,
        importing: Boolean,
        owner: Long?,
        recoveryCode: String? = null,
        mergeToken: String? = null,
    ): Long {
        val address = data.addresses.single { it.derivationIndex == 0 }.address
        val cached = verified?.takeIf { it.first == address }?.second
        val profile = cached ?: when {
            mergeToken != null -> registration.merge(data, mergeToken, recoveryCode)
            recoveryCode != null -> registration.recover(data, owner, recoveryCode)
            else -> registration.enroll(data, importing, owner)
        }
        verified = address to profile

        val id = walletCreationRepository.insertNewCryptoAddresses(data, profile)
        profile.mergeAttemptId?.let(registration::completeMerge)

        return id
    }

    private fun GeneratedWalletData.toWalletAddressesData(): WalletAddressesData = WalletAddressesData(
        entropy = this.entropy,
        addresses = this.addresses.map { addr ->
            WalletAddressesData.AddressData(
                address = addr.address,
                publicKey = addr.publicKey,
                sotIndex = addr.sotIndex,
                derivationIndex = addr.derivationIndex,
            )
        }
    )

    private fun RecoveredAddressData.toWalletAddressesData(): WalletAddressesData = WalletAddressesData(
        entropy = this.entropy,
        addresses = this.addresses.map { addr ->
            WalletAddressesData.AddressData(
                address = addr.address,
                publicKey = addr.publicKey,
                sotIndex = addr.sotIndex,
                derivationIndex = addr.derivationIndex,
            )
        }
    )

    private fun Throwable.toCreationFailure(): WalletCreationState.Failed {
        if (this is NetworkError.ConnectionError || cause is NetworkError.ConnectionError) {
            return WalletCreationState.Failed("Нет связи", "Проверьте подключение к интернету и повторите попытку.")
        }

        val message = when {
            this is DeviceUnavailable -> "Не удалось зарегистрировать устройство. Проверьте сеть и повторите попытку."
            this is NetworkError.TimeoutError || cause is NetworkError.TimeoutError ->
                "Сервер не ответил вовремя. Результат создания пока неизвестен."
            this is UserError.ConsentNotAccepted -> "Необходимо принять соглашение."
            this is UserError.DeviceAlreadyRegistered -> "Устройство уже зарегистрировано."
            this is WalletError.AddressAlreadyExists -> "Этот адрес уже зарегистрирован."
            this is WalletError.Unauthorized -> "Не удалось подтвердить доступ к профилю."
            this is UserError.ServerError || this is WalletError.ServerError -> "Ошибка сервера. Попробуйте позже."
            else -> "Не удалось сохранить кошелёк. Повторите попытку."
        }

        return WalletCreationState.Failed("Не удалось завершить", message)
    }
}
