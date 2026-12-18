package com.profpay.wallet.presentation.viewmodel.createorrecovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.network.exception.NetworkError
import com.profpay.domain.user.exception.UserError
import com.profpay.domain.user.model.local.UserProfile
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.exception.WalletError
import com.profpay.domain.wallet.model.GeneratedWalletData
import com.profpay.domain.wallet.model.RecoveredAddressData
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.domain.wallet.model.WalletAddressesData
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.wallet.initializer.DeviceUnavailable
import dagger.hilt.android.lifecycle.HiltViewModel
import io.sentry.Sentry
import io.sentry.SentryLevel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface WalletCreationState {
    data object Ready : WalletCreationState

    data object Saving : WalletCreationState

    data class Saved(
        val needsSelection: Boolean
    ) : WalletCreationState

    // У каждой попытки свой ползунок, даже если подряд пришли одинаковые ошибки.
    class Failed(
        val title: String,
        val message: String,
        val retryable: Boolean = false,
    ) : WalletCreationState
}

@HiltViewModel
class WalletAddedViewModel @Inject constructor(
    private val registration: WalletEnrollment,
    private val walletCreationRepository: WalletCreationRepository,
    private val activeWallets: ActiveWalletManager,
) : ViewModel() {

    // У создания и восстановления свои записи в стеке навигации и свои экземпляры ViewModel.
    private val _creation = MutableStateFlow<WalletCreationState>(WalletCreationState.Ready)
    val creation = _creation.asStateFlow()

    private var verified: Pair<String, UserProfile>? = null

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
    ) = viewModelScope.launch {
        val previous = _creation.value
        if (previous != WalletCreationState.Ready && (previous as? WalletCreationState.Failed)?.retryable != true) {
            return@launch
        }
        if (!_creation.compareAndSet(previous, WalletCreationState.Saving)) return@launch

        try {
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
                )
            }

            _creation.value = WalletCreationState.Saved(needsSelection = !activateIfNeeded(id))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: DeviceUnavailable) {
            _creation.value = WalletCreationState.Failed(
                title = "Устройство не готово",
                message = "Не удалось получить токен уведомлений. Проверьте соединение и повторите попытку.",
                retryable = true,
            )
        } catch (_: Exception) {
            _creation.value = WalletCreationState.Failed(
                title = "Не удалось восстановить кошелёк",
                message = "Вернитесь к вводу seed-фразы и повторите попытку.",
            )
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

    private suspend fun save(data: WalletAddressesData, importing: Boolean, owner: Long?): Long {
        val address = data.addresses.single { it.derivationIndex == 0 }.address
        val profile = verified?.takeIf { it.first == address }?.second
            ?: registration.enroll(data, importing, owner).also { verified = address to it }

        return walletCreationRepository.insertNewCryptoAddresses(data, profile)
    }

    private fun GeneratedWalletData.toWalletAddressesData(): WalletAddressesData {
        return WalletAddressesData(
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
    }

    private fun RecoveredAddressData.toWalletAddressesData(): WalletAddressesData {
        return WalletAddressesData(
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
