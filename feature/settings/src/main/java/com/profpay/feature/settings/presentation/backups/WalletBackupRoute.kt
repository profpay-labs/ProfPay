package com.profpay.feature.settings.presentation.backups

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.core.ui.documents.rememberDocumentLauncher
import com.profpay.feature.settings.presentation.backups.model.BackupMergePrompt
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupScreenEvent
import com.profpay.feature.settings.presentation.backups.model.toUiState
import com.profpay.feature.settings.presentation.components.SettingsFrame

@Composable
fun WalletBackupRoute(
    restoreOnly: Boolean,
    onBack: () -> Unit,
    onSeed: () -> Unit,
    onRestored: () -> Unit,
    frame: SettingsFrame,
    mergeSheet: @Composable (BackupMergePrompt, onConfirm: () -> Unit, onCancel: () -> Unit) -> Unit,
    viewModel: WalletBackupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val create = rememberDocumentLauncher(ActivityResultContracts.CreateDocument("application/octet-stream"))
    val open = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())

    DisposableEffect(viewModel) {
        onDispose { viewModel.leaveScreen() }
    }

    LaunchedEffect(viewModel, lifecycle) {
        viewModel.start(restoreOnly)
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.picker.collect { pick ->
                val request = viewModel.documentLaunched(pick) ?: return@collect
                val abandoned = { viewModel.pickerFailed(pick, request) }

                try {
                    if (pick.create) {
                        create.launch(pick.name, abandoned) { viewModel.documentReturned(pick, request, it) }
                    } else {
                        open.launch(arrayOf("*/*"), abandoned) { viewModel.documentReturned(pick, request, it) }
                    }
                } catch (_: ActivityNotFoundException) {
                    viewModel.pickerFailed(pick, request)
                } catch (_: SecurityException) {
                    viewModel.pickerFailed(pick, request)
                }
            }
        }
    }

    fun back() {
        when (state.page) {
            BackupPage.Restored -> onRestored()
            BackupPage.Saved, BackupPage.Revoked, BackupPage.Checked -> viewModel.home()
            else -> viewModel.back(onBack)
        }
    }

    BackHandler { back() }
    WalletBackupScreen(
        state = state.toUiState(),
        frame = frame,
        onEvent = { event ->
            when (event) {
                is BackupScreenEvent.Create -> viewModel.create(event.drive, event.automatic)
                is BackupScreenEvent.Show -> viewModel.show(event.page, event.file)
                is BackupScreenEvent.ChooseFile -> viewModel.choose(event.drive, event.file)
                is BackupScreenEvent.SelectWallet -> viewModel.toggle(event.address)
                BackupScreenEvent.ToggleAll -> viewModel.toggleAll()
                is BackupScreenEvent.SelectDestination -> viewModel.destination(event.drive)
                BackupScreenEvent.Refresh -> viewModel.refresh()
                BackupScreenEvent.Restore -> viewModel.restore()
                BackupScreenEvent.DisableAutoBackup -> viewModel.disableAuto()
                BackupScreenEvent.Revoke -> viewModel.revoke()
            }
        },
        onPassword = viewModel::password,
        onSeed = onSeed,
        onBack = ::back,
    )

    state.merge?.let { prompt ->
        mergeSheet(prompt, { viewModel.confirmMerge(prompt) }, viewModel::cancelMerge)
    }
}
