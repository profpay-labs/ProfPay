package com.profpay.wallet.presentation.viewmodel.createorrecovery

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.domain.user.exception.UserError
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.exception.WalletError
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.wallet.initializer.DeviceUnavailable
import com.profpay.wallet.security.DocumentAccessExpired
import com.profpay.wallet.security.WalletDocumentAccess
import com.profpay.wallet.security.WalletDocumentAccess.Request
import com.profpay.wallet.security.WalletDocumentAccess.Session
import com.profpay.wallet.wallet.WalletLocalSaveFailed
import com.profpay.wallet.wallet.WalletOnboarding
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import io.sentry.SentryLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
class WalletAddedViewModel @Inject internal constructor(
    private val onboarding: WalletOnboarding,
    private val documentAccess: WalletDocumentAccess,
) : ViewModel() {

    // У создания и восстановления свои записи в стеке навигации и свои экземпляры ViewModel.
    private val _creation = MutableStateFlow<WalletCreationState>(WalletCreationState.Ready)
    val creation = _creation.asStateFlow()

    // Живёт только до выхода с экрана. Повторный запрос после одобрения подписывает то же предложение.
    private var approvedMerge: WalletCreationState.MergeRequired? = null

    fun onWalletCreatedClicked(walletData: GeneratedWalletData) = viewModelScope.launch {
        val previous = _creation.value
        if (previous != WalletCreationState.Ready && previous !is WalletCreationState.Failed) return@launch
        if (!_creation.compareAndSet(previous, WalletCreationState.Saving)) return@launch

        try {
            val next = onboarding.create(walletData)
            _creation.value = WalletCreationState.Saved(needsSelection = next == WalletOnboarding.NextStep.ChooseWallet)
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
        onboarding.discardVerification()
        _creation.value = WalletCreationState.Cancelled
    }

    internal fun restoreFromFile(
        recovery: RecoveryResult.Success,
        session: Session,
        resolver: ContentResolver,
        uri: Uri,
        password: CharArray,
    ) = attemptRecovery(recovery, document = WalletOnboarding.RecoveryDocument(session, resolver, uri, password))

    internal fun documentLaunched(): Request? = documentAccess.begin()

    internal fun documentReturned(request: Request) = documentAccess.returned(request)

    internal fun documentCancelled(request: Request) = documentAccess.cancel(request)

    internal fun canUseDocument(session: Session) = documentAccess.isCurrent(session)

    internal suspend fun awaitDocumentInvalidation(session: Session) = documentAccess.awaitInvalidation(session)

    internal suspend fun awaitDocumentSession(request: Request): Session? = try {
        documentAccess.awaitSession(request)
    } catch (_: DocumentAccessExpired) {
        null
    }

    internal fun documentUnavailable() {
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
        document: WalletOnboarding.RecoveryDocument? = null,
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
            document != null -> failure?.canOpenRecoveryFile == true && documentAccess.isCurrent(document.access)
            else -> previous == WalletCreationState.Ready || retry
        }

        if (!allowed || !_creation.compareAndSet(previous, WalletCreationState.Saving)) {
            document?.clearPassword()
            return@launch
        }

        if (consent != null) approvedMerge = consent

        val merge = approvedMerge?.takeIf { it.address == root }

        try {
            val offer = merge?.offer
            val next = onboarding.restore(recovery, mergeToken = offer?.token, document = document)

            _creation.value = WalletCreationState.Saved(
                needsSelection = next == WalletOnboarding.NextStep.ChooseWallet,
                offerRecoveryFile = offer != null && offer.protectedAfterMerge && !offer.keepsRecoveryFile,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DocumentAccessExpired) {
            val interrupted = checkNotNull(failure)
            _creation.value = WalletCreationState.Failed(
                title = "Выбор файла прерван",
                message = "Откройте проводник заново.",
                retryable = true,
                profileAdmission = interrupted.profileAdmission,
                allowRecoveryFile = interrupted.allowRecoveryFile,
                mergeApproval = interrupted.mergeApproval,
                filePickerFailed = true,
            )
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
                    error is WalletLocalSaveFailed -> WalletCreationState.Failed(
                        "Импорт не завершён",
                        "Повторите проверку, чтобы завершить импорт этого кошелька.",
                        retryable = true,
                    )
                    document != null -> WalletCreationState.Failed(
                        "Не удалось восстановить профиль",
                        "Проверьте пароль, резервный файл и подключение к сети.",
                        retryable = true,
                        profileAdmission = RestoreAdmission.InvalidRecoveryFile,
                        mergeApproval = merge != null,
                    )
                    merge != null -> WalletCreationState.Failed(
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
            document?.clearPassword()
        }
    }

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
