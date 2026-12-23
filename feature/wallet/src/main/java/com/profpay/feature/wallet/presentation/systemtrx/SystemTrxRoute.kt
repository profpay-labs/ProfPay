package com.profpay.feature.wallet.presentation.systemtrx

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.core.ui.documents.rememberDocumentLauncher
import com.profpay.domain.wallet.usecase.SystemTrxOperations.BackupRequest
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.feature.wallet.presentation.components.share.receiveShareIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun SystemTrxRoute(
    onBack: () -> Unit,
    onHistory: () -> Unit,
    whenOnline: (() -> Unit) -> Unit,
    viewModel: WalletSystemTRXScreenViewModel = hiltViewModel(),
    reissueViewModel: ReissueCentralAddressViewModel = hiltViewModel(),
) {
    val reserve by viewModel.reserve.collectAsStateWithLifecycle()
    val account = reserve?.account
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val resources = context.resources
    val scope = rememberCoroutineScope()
    val messages = rememberWalletMessages()

    var busy by remember { mutableStateOf(false) }

    fun perform(success: Int, action: suspend () -> Unit) {
        if (busy) return

        busy = true

        scope.launch {
            try {
                action()
                messages.success(resources.getString(success))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: DocumentAccessExpired) {
                messages.signal(
                    resources.getString(R.string.system_trx_file_access_expired),
                    resources.getString(R.string.system_trx_file_retry),
                )
            } catch (_: Exception) {
                messages.signal(
                    resources.getString(R.string.system_trx_operation_failed),
                    resources.getString(R.string.system_trx_operation_failed_description),
                )
            } finally {
                busy = false
            }
        }
    }

    fun pickDocument(launch: (BackupRequest) -> Unit) {
        val request = viewModel.beginDocument()
        if (request == null) {
            messages.signal(
                resources.getString(R.string.system_trx_wallet_not_selected),
                resources.getString(R.string.system_trx_choose_wallet),
            )
            return
        }

        try {
            launch(request)
        } catch (_: ActivityNotFoundException) {
            messages.signal(
                resources.getString(R.string.system_trx_picker_unavailable),
                resources.getString(R.string.system_trx_picker_open_failed),
            )
        } catch (_: SecurityException) {
            messages.signal(
                resources.getString(R.string.system_trx_picker_forbidden),
                resources.getString(R.string.system_trx_picker_forbidden_description),
            )
        }
    }

    val save = rememberDocumentLauncher(ActivityResultContracts.CreateDocument("application/octet-stream"))
    val open = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())

    val backupMode = when {
        reserve == null -> null
        account?.keyAvailable == true -> SystemTrxBackupMode.Available
        account != null -> SystemTrxBackupMode.KeyUnavailable
        else -> SystemTrxBackupMode.Missing
    }

    val reissue: (() -> Unit)? = if (account?.keyAvailable == true) {
        { whenOnline { reissueViewModel.reissueCentralAddress() } }
    } else {
        null
    }

    CustomScaffoldWallet(messages = messages) { bottomPadding ->
        SystemTrxScreen(
            address = account?.address.orEmpty(),
            balanceSun = account?.trxBalance,
            bottomPadding = bottomPadding.dp,
            backupMode = backupMode,
            backupEnabled = !busy,
            onSaveBackup = {
                pickDocument { request ->
                    save.launch(
                        input = "ProfPay-TRX.pptrx",
                        onAbandoned = { viewModel.documentCancelled(request) },
                    ) { uri ->
                        if (viewModel.documentReturned(request) && uri != null) {
                            perform(R.string.system_trx_backup_saved) {
                                viewModel.saveBackup(request, uri)
                            }
                        }
                    }
                }
            },
            onOpenBackup = {
                pickDocument { request ->
                    open.launch(
                        input = arrayOf("*/*"),
                        onAbandoned = { viewModel.documentCancelled(request) },
                    ) { uri ->
                        if (viewModel.documentReturned(request) && uri != null) {
                            val success = if (account?.keyAvailable == true) {
                                R.string.system_trx_backup_verified
                            } else {
                                R.string.system_trx_backup_restored
                            }

                            perform(success) {
                                viewModel.restoreBackup(request, uri)
                            }
                        }
                    }
                }
            },
            onCreate = { perform(R.string.system_trx_created) { viewModel.createReserve() } },
            onHistory = onHistory,
            onReissue = reissue,
            onCopy = { address ->
                scope.launch {
                    val clip = ClipData.newPlainText("Wallet address", address)
                    messages.copy(clipboard, clip, resources.getString(R.string.system_trx_address_copied))
                }
            },
            onShare = { address ->
                try {
                    val chooser = Intent.createChooser(
                        receiveShareIntent(address, "TRX"),
                        resources.getString(R.string.system_trx_share_address),
                    )
                    context.startActivity(chooser)
                } catch (_: ActivityNotFoundException) {
                    messages.signal(
                        resources.getString(R.string.system_trx_share_failed),
                        resources.getString(R.string.system_trx_copy_manually),
                    )
                }
            },
            header = { actions ->
                CustomTopAppBar(
                    title = stringResource(R.string.system_trx_title),
                    goToBack = onBack,
                    actions = actions,
                )
            },
        )
    }
}
