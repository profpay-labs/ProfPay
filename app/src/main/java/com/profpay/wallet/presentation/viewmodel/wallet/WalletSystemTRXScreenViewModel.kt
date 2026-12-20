package com.profpay.wallet.presentation.viewmodel.wallet

import android.content.ContentResolver
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.tron.Tron
import com.profpay.domain.wallet.ActiveWalletManager
import com.profpay.domain.wallet.model.local.CentralAddressLocal
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class WalletSystemTRXScreenViewModel
    @Inject
    constructor(
        private val centralAddressLocalRepository: CentralAddressLocalRepository,
        private val tron: Tron,
        private val active: ActiveWalletManager,
        private val lock: AppLockManager,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        internal val reserve = centralAddressLocalRepository
            .observe()
            .map { account -> ReserveState(account, account == null && centralAddressLocalRepository.exists()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        fun launchDocumentPicker(launch: () -> Unit) {
            lock.documentLaunched(SystemClock.elapsedRealtime())

            try {
                launch()
            } catch (error: RuntimeException) {
                lock.cancelDocumentReturn()
                throw error
            }
        }

        fun documentReturned() = lock.documentReturned()

        private suspend fun awaitUnlock() {
            if (lock.requiresUnlock()) lock.isLocked.first { !it }
        }

        suspend fun createReserve() = withContext(ioDispatcher) {
            check(!lock.requiresUnlock())
            val generated = tron.addressUtilities.generateSingleAddress()

            centralAddressLocalRepository.insert(
                CentralAddressLocal(
                    address = generated.address,
                    publicKey = generated.publicKey,
                    privateKey = generated.privateKey,
                ),
            )
        }

        suspend fun saveBackup(resolver: ContentResolver, uri: Uri) = withContext(ioDispatcher) {
            awaitUnlock()

            val id = active.activeWalletId
            val data = centralAddressLocalRepository.exportBackup(id)
            checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(data) }

            val saved = readBackup(resolver, uri)
            check(saved.contentEquals(data))
            centralAddressLocalRepository.restoreBackup(id, saved)
        }

        suspend fun restoreBackup(resolver: ContentResolver, uri: Uri) = withContext(ioDispatcher) {
            awaitUnlock()
            val data = readBackup(resolver, uri)
            check(!lock.requiresUnlock())

            centralAddressLocalRepository.restoreBackup(active.activeWalletId, data)
        }

        private fun readBackup(resolver: ContentResolver, uri: Uri): ByteArray =
            checkNotNull(resolver.openInputStream(uri)).use { input ->
                val buffer = ByteArray(257)
                var size = 0

                while (size < buffer.size) {
                    val count = input.read(buffer, size, buffer.size - size)
                    if (count < 0) break
                    check(count > 0)

                    size += count
                }
                require(size in 1..256)

                buffer.copyOf(size)
            }
    }

internal class ReserveState(
    val account: CentralAddressLocal?,
    val unavailable: Boolean,
)
