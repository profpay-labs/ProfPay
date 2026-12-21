package com.profpay.wallet.presentation.viewmodel.wallet.walletSot

import androidx.lifecycle.LiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.liveData
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.CryptoManager
import com.profpay.core.tron.Tron
import com.profpay.data.transfer.service.SotActivation
import com.profpay.domain.transfer.repository.WalletHistorySync
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.GeneralAddressUpdateParams
import com.profpay.domain.wallet.model.SotAddressParams
import com.profpay.domain.wallet.model.UpdateDerivedIndexParams
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletRepository
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class WalletSotViewModel @Inject constructor(
    private val addressLocalRepository: AddressLocalRepository,
    private val walletProfileLocalRepository: WalletProfileLocalRepository,
    private val storage: WalletCreationRepository,
    private val history: WalletHistorySync,
    private val profileLocalRepository: ProfileLocalRepository,
    private val tron: Tron,
    private val activation: SotActivation,
    private val cryptoManager: CryptoManager,
    private val activeWalletManager: ActiveWalletManager,
    private val walletRepository: WalletRepository,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    private val changing = MutableStateFlow(false)
    private val failure = MutableStateFlow<String?>(null)
    val replacementError = failure.asStateFlow()

    fun getAddressesSotsWithTokensByBlockchain(
        blockchainName: String,
    ): LiveData<List<AddressWithTokensLocal>> {
        val walletId = activeWalletManager.activeWalletId
        return liveData(ioDispatcher) {
            emitSource(addressLocalRepository.observeSotsWithTokensByBlockchain(walletId, blockchainName).asLiveData())
        }
    }

    fun clearError() {
        failure.value = null
    }

    fun creationOfANewCell(cell: WalletAddressLocal) = viewModelScope.launch(ioDispatcher) {
        if (!changing.compareAndSet(expect = false, update = true)) return@launch
        failure.value = null

        try {
            val walletId = cell.walletId
            check(walletId == activeWalletManager.activeWalletId && cell.sotIndex in 1..6)
            val root = addressLocalRepository.getGeneralAddressByWalletId(walletId)
            val indices = addressLocalRepository.getSortedDerivationIndices(walletId).toMutableList()
            check(indices.size == 6 && indices[cell.sotIndex - 1] == cell.sotDerivationIndex)

            val next = indices.max() + 1
            require(next <= 998)
            val params = replacement(cell, root, next)
            check(walletId == activeWalletManager.activeWalletId)
            walletRepository.updateDerivedIndex(params).getOrThrow()

            indices[cell.sotIndex - 1] = next
            storage.synchronizeCells(walletId, root, indices)
            if (walletId == activeWalletManager.activeWalletId) {
                activation.activate(listOf(params.newSotAddress.address))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // После таймаута сервер уже мог принять замену. Повторно запрос не отправляем.
            history.requestBalanceRefresh(cell.walletId)
            failure.value = "Проверьте адрес после обновления. Возможно, соту уже заменили на другом устройстве."
        } finally {
            changing.value = false
        }
    }

    private suspend fun replacement(cell: WalletAddressLocal, root: String, next: Int): UpdateDerivedIndexParams {
        val cipher = walletProfileLocalRepository.getCipherData(cell.walletId)
        val entropy = cryptoManager.decrypt(root, cipher.iv, cipher.cipherText)
        val key = try {
            tron.addressUtilities.deriveKeyAtIndex(entropy, next.toLong())
        } finally {
            entropy.fill(0)
        }

        val address = checkNotNull(tron.addressUtilities.publicKeyToAddress(key.publicKeyBytes))

        return UpdateDerivedIndexParams(
            appId = profileLocalRepository.getAppId(),
            oldSotAddress = cell.address,
            newSotAddress = SotAddressParams(address, key.publicKeyHex, cell.sotIndex, next),
            generalAddress = GeneralAddressUpdateParams(root, cell.sotDerivationIndex, next),
        )
    }
}
