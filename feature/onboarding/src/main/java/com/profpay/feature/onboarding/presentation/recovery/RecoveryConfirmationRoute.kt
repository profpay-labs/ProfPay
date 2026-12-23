package com.profpay.feature.onboarding.presentation.recovery

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.profpay.core.security.lock.WalletDocumentAccess.Request
import com.profpay.core.security.lock.WalletDocumentAccess.Session
import com.profpay.core.ui.documents.rememberDocumentLauncher
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.feature.onboarding.presentation.model.WalletAddedViewModel
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.onboarding.presentation.recovery.input.RecoverWalletViewModel
import com.profpay.wallet.presentation.ui.theme.applyWalletBars
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private class RecoveryPreview(
    recovery: RecoveryResult.Success?
) {
    val local = recovery is RecoveryResult.Success.Local
    val addresses = recovery?.activeCellAddresses().orEmpty()
}

@Composable
fun RecoveryConfirmationRoute(
    goToHome: () -> Unit,
    goToBack: () -> Unit,
    viewModel: RecoverWalletViewModel = hiltViewModel(),
    added: WalletAddedViewModel = hiltViewModel(),
    goToRecoveryFile: () -> Unit = goToHome,
    profileFileDialog: @Composable (Uri, dismiss: () -> Unit, confirm: (CharArray) -> Unit) -> Unit,
) {
    val result by viewModel.recoveryResult.collectAsStateWithLifecycle()
    val state by added.creation.collectAsStateWithLifecycle()

    val recovery = result as? RecoveryResult.Success
    val preview = remember(recovery) { RecoveryPreview(recovery) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val openHome by rememberUpdatedState(goToHome)
    val openRecoveryFile by rememberUpdatedState(goToRecoveryFile)
    val activity = LocalActivity.current as? ComponentActivity
    val resolver = LocalContext.current.contentResolver

    val dark = MaterialTheme.colorScheme.isGraphite

    // На время выхода оставляем в кадре только публичные данные, без материала ключей.
    var outgoing by remember { mutableStateOf<RecoveryPreview?>(null) }
    var pickedFile by remember(recovery) { mutableStateOf<Pair<Request, Uri>?>(null) }
    var fileSession by remember(recovery) { mutableStateOf<Session?>(null) }
    val picker = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())

    LaunchedEffect(pickedFile) {
        val file = pickedFile ?: return@LaunchedEffect
        val access = added.awaitDocumentSession(file.first)
        fileSession = access
        if (access != null) added.awaitDocumentInvalidation(access)

        pickedFile = null
        fileSession = null
    }

    LifecycleResumeEffect(activity, dark) {
        activity?.applyWalletBars(dark, immersive = true)
        onPauseOrDispose { activity?.applyWalletBars(dark) }
    }

    fun back() {
        val current = added.creation.value
        if (outgoing != null || current == WalletCreationState.Saving || current is WalletCreationState.Saved) return

        outgoing = preview
        added.cancelRecovery()
        viewModel.clearRecoveryResult()
        goToBack()
    }

    BackHandler { back() }

    val saved = state as? WalletCreationState.Saved
    LaunchedEffect(saved, lifecycle) {
        if (saved != null) {
            delay((if (saved.needsSelection) 2600L else 900L).milliseconds)
            lifecycle.withResumed {
                outgoing = preview
                viewModel.clearRecoveryResult()
                if (saved.offerRecoveryFile && !saved.needsSelection) openRecoveryFile() else openHome()
            }
        }
    }

    val visible = outgoing ?: preview
    RecoveryConfirmationScreen(
        local = visible.local,
        addresses = visible.addresses,
        state = state,
        onBack = ::back,
        onConfirm = {
            if (outgoing == null && recovery != null && recovery === viewModel.recoveryResult.value) {
                added.onWalletRecoveryClicked(recovery)
            }
        },
        openRecoveryFile = open@{
            val failure = added.creation.value as? WalletCreationState.Failed ?: return@open
            if (pickedFile != null || !failure.canOpenRecoveryFile) return@open

            val request = added.documentLaunched() ?: return@open

            try {
                picker.launch(
                    arrayOf("application/octet-stream", "*/*"),
                    onAbandoned = { added.documentCancelled(request) },
                ) { uri ->
                    if (recovery !== viewModel.recoveryResult.value || added.creation.value !== failure) {
                        added.documentCancelled(request)
                    } else if (added.documentReturned(request)) {
                        fileSession = null
                        pickedFile = uri?.let { request to it }
                    }
                }
            } catch (_: ActivityNotFoundException) {
                added.documentUnavailable()
            } catch (_: SecurityException) {
                added.documentUnavailable()
            }
        },
        onMerge = { offer ->
            if (outgoing == null &&
                recovery is RecoveryResult.Success.Import &&
                recovery === viewModel.recoveryResult.value
            ) {
                added.confirmMerge(recovery, offer)
            }
        },
    )

    val file = pickedFile
    val access = fileSession
    if (file != null && recovery != null && access != null && added.canUseDocument(access) &&
        (state as? WalletCreationState.Failed)?.canOpenRecoveryFile == true
    ) {
        profileFileDialog(file.second, { pickedFile = null }) { password ->
            pickedFile = null
            added.restoreFromFile(recovery, access, resolver, file.second, password)
        }
    }
}

fun RecoveryResult.Success.activeCellAddresses(): Map<Int, String> {
    val slots = when (this) {
        is RecoveryResult.Success.Local -> addresses.associate { it.sotIndex.toInt() to it.address }
        is RecoveryResult.Success.Import -> addressData.addresses.associate { it.sotIndex.toInt() to it.address }
    }
    return slots.filterKeys { it >= 0 }.toSortedMap()
}
