package com.profpay.feature.onboarding.presentation.model

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.ApiException
import com.profpay.core.network.exception.NetworkError
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.security.lock.WalletDocumentAccess
import com.profpay.core.security.lock.WalletDocumentAccess.Request
import com.profpay.core.security.lock.WalletDocumentAccess.Session
import com.profpay.domain.user.exception.DeviceUnavailable
import com.profpay.domain.user.exception.UserError
import com.profpay.domain.user.repository.ProfileAccessRequired
import com.profpay.domain.user.repository.ProfileMergeRequired
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.domain.wallet.exception.WalletError
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.usecase.WalletLocalSaveFailed
import com.profpay.feature.onboarding.operation.WalletOnboarding
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import io.sentry.SentryLevel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WalletAddedViewModel @Inject constructor(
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

        _creation.value = failure.withFilePickerError(
            title = "Файл недоступен",
            message = "Не удалось открыть системный выбор файла.",
        )
    }

    private fun attemptRecovery(
        recovery: RecoveryResult.Success,
        consent: WalletCreationState.MergeRequired? = null,
        document: WalletOnboarding.RecoveryDocument? = null,
    ) = viewModelScope.launch {
        val previous = _creation.value
        val root = (recovery as? RecoveryResult.Success.Import)
            ?.addressData
            ?.addresses
            ?.singleOrNull { it.derivationIndex == 0 }
            ?.address

        if (!canStartRecovery(previous, root, consent, document) ||
            !_creation.compareAndSet(previous, WalletCreationState.Saving)
        ) {
            document?.clearPassword()
            return@launch
        }

        if (consent != null) approvedMerge = consent

        val merge = approvedMerge?.takeIf { it.address == root }
        val offer = merge?.offer

        try {
            val next = onboarding.restore(recovery, mergeToken = offer?.token, document = document)

            _creation.value = WalletCreationState.Saved(
                needsSelection = next == WalletOnboarding.NextStep.ChooseWallet,
                offerRecoveryFile = offer != null && offer.protectedAfterMerge && !offer.keepsRecoveryFile,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (required: ProfileMergeRequired) {
            approvedMerge = null
            _creation.value = WalletCreationState.MergeRequired(checkNotNull(root), required.offer)
        } catch (error: Exception) {
            _creation.value = error.toRecoveryFailure(previous as? WalletCreationState.Failed, merge, document != null)
        } finally {
            document?.clearPassword()
        }
    }

    private fun canStartRecovery(
        previous: WalletCreationState,
        root: String?,
        consent: WalletCreationState.MergeRequired?,
        document: WalletOnboarding.RecoveryDocument?,
    ): Boolean {
        if (consent != null) return previous === consent && consent.address == root
        if (previous is WalletCreationState.MergeRequired) return false

        val approved = approvedMerge
        if (approved != null && approved.address != root) return false

        val failure = previous as? WalletCreationState.Failed
        if (document != null) {
            return failure?.canOpenRecoveryFile == true && documentAccess.isCurrent(document.access)
        }

        return previous == WalletCreationState.Ready ||
            (failure?.retryable == true && failure.profileAdmission != RestoreAdmission.Denied)
    }

    private fun Exception.toRecoveryFailure(
        previous: WalletCreationState.Failed?,
        merge: WalletCreationState.MergeRequired?,
        fromFile: Boolean,
    ): WalletCreationState.Failed = when (this) {
        is DocumentAccessExpired -> checkNotNull(previous).withFilePickerError(
            title = "Выбор файла прерван",
            message = "Откройте проводник заново.",
        )

        is ProfileAccessRequired -> admission.toApprovalFailure(previous, merge)

        is DeviceUnavailable -> WalletCreationState.Failed(
            title = "Устройство не готово",
            message = "Не удалось получить токен уведомлений. Проверьте соединение и повторите попытку.",
            retryable = true,
        )

        else -> toImportFailure(fromFile, merging = merge != null)
    }

    private fun WalletCreationState.Failed.withFilePickerError(
        title: String,
        message: String,
    ) = WalletCreationState.Failed(
        title = title,
        message = message,
        retryable = true,
        profileAdmission = profileAdmission,
        allowRecoveryFile = allowRecoveryFile,
        mergeApproval = mergeApproval,
        filePickerFailed = true,
    )

    private fun RestoreAdmission.toApprovalFailure(
        previous: WalletCreationState.Failed?,
        merge: WalletCreationState.MergeRequired?,
    ): WalletCreationState.Failed {
        val merging = merge != null
        val (title, message) = when (this) {
            RestoreAdmission.Waiting -> {
                val title = if (merging) "Подтвердите объединение" else "Подтвердите вход"
                val message = when {
                    merging ->
                        "На доверенном телефоне другого профиля откройте «Настройки» → «Безопасность» → «Активные устройства»."
                    previous?.profileAdmission != null ->
                        "Вход ещё не подтверждён. Проверьте запрос на доверенном телефоне."
                    else -> "Разрешите вход в ProfPay и вернитесь на этот телефон."
                }

                title to message
            }

            RestoreAdmission.Denied -> if (merging) {
                "Объединение отклонено" to "Кошелёк не импортирован. Оба профиля остались без изменений."
            } else {
                "Вход отклонён" to
                    "На доверенном телефоне отклонили запрос. Кошелёк не добавлен. Повторите восстановление позже."
            }

            RestoreAdmission.InvalidRecoveryFile ->
                "Файл не подошёл" to "Файл отозван, уже использован или выдан для другого профиля."
            RestoreAdmission.Allowed -> error("Unexpected restore admission")
        }

        return WalletCreationState.Failed(
            title = title,
            message = message,
            retryable = this != RestoreAdmission.Denied,
            profileAdmission = this,
            allowRecoveryFile = merge?.offer?.hasRecoveryFile ?: true,
            mergeApproval = merging,
        )
    }

    private fun Exception.toImportFailure(
        fromFile: Boolean,
        merging: Boolean,
    ): WalletCreationState.Failed = when ((this as? ApiException)?.errorCode) {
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
            // После сбоя локальной записи проверенный файл открывать повторно не нужно.
            fromFile && this !is WalletLocalSaveFailed -> WalletCreationState.Failed(
                "Не удалось восстановить профиль",
                "Проверьте пароль, резервный файл и подключение к сети.",
                retryable = true,
                profileAdmission = RestoreAdmission.InvalidRecoveryFile,
                mergeApproval = merging,
            )

            merging || this is WalletLocalSaveFailed -> WalletCreationState.Failed(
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
