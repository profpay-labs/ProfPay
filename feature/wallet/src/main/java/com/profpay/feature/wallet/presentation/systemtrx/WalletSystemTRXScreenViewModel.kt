package com.profpay.feature.wallet.presentation.systemtrx

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.security.backup.SystemTrxBackupDocuments
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.usecase.SystemTrxOperations
import com.profpay.domain.wallet.usecase.SystemTrxOperations.BackupRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class WalletSystemTRXScreenViewModel @Inject constructor(
    private val operations: SystemTrxOperations,
    private val documents: SystemTrxBackupDocuments,
) : ViewModel() {
    val reserve = operations.observeSummary()
        .map(::ReserveState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun beginDocument(): BackupRequest? = operations.beginDocument()

    fun documentReturned(request: BackupRequest): Boolean = operations.documentReturned(request)

    fun documentCancelled(request: BackupRequest) = operations.documentCancelled(request)

    suspend fun createReserve() = operations.createReserve()

    suspend fun saveBackup(request: BackupRequest, uri: Uri) = documents.save(request, uri)

    suspend fun restoreBackup(request: BackupRequest, uri: Uri) = documents.restore(request, uri)
}

data class ReserveState(val account: CentralAddressSummary?)
