package com.profpay.feature.settings.presentation.security.devices

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.WalletSpace
import com.profpay.core.ui.documents.rememberDocumentLauncher
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.security.devices.notices.AccessResult
import com.profpay.feature.settings.presentation.security.devices.notices.DecisionResult
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileDialog
import com.profpay.feature.settings.security.devices.WalletDeviceAccess.Document
import com.profpay.feature.settings.security.devices.WalletDeviceAccess.Session

@Composable
fun SettingsDevicesRoute(
    viewModel: WalletDevicesViewModel,
    frame: SettingsFrame,
    securityNotificationsEnabled: () -> Boolean,
    securityNotificationSettings: () -> Intent,
    onBack: () -> Unit,
    openReserve: () -> Unit,
    afterMerge: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val session = state.session
    var securityEnabled by remember { mutableStateOf(true) }
    var pickedFile by remember { mutableStateOf<Pair<Document, Uri>?>(null) }
    var passwordSession by remember { mutableStateOf<Session?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }

    val save = rememberDocumentLauncher(ActivityResultContracts.CreateDocument("application/octet-stream"))

    LaunchedEffect(pickedFile) {
        passwordSession = pickedFile?.first?.let { viewModel.awaitDocumentSession(it) }
    }

    fun createFile() {
        val document = viewModel.documentLaunched(session) ?: return

        try {
            save.launch("ProfPay-profile.ppprofile", onAbandoned = { viewModel.documentCancelled(document) }) { uri ->
                if (viewModel.documentReturned(document)) {
                    passwordSession = null
                    pickedFile = uri?.let { document to it }
                }
            }
        } catch (_: ActivityNotFoundException) {
            fileError = "Не удалось открыть приложение для выбора файла."
        } catch (_: SecurityException) {
            fileError = "Android не разрешил открыть выбор файла."
        }
    }

    val file = pickedFile
    if (file != null && session != null && passwordSession == session && state.status?.wallet == file.first.wallet) {
        key(session, file) {
            ProfileRecoveryFileDialog(
                replacing = state.status?.protection?.hasRecoveryFile == true,
                dismiss = { pickedFile = null },
            ) { password ->
                if (pickedFile === file) {
                    pickedFile = null
                    viewModel.saveRecoveryFile(session, file.first, context.contentResolver, file.second, password)
                } else {
                    password.fill('\u0000')
                }
            }
        }
    }

    val feedback = state.feedback
    val error = fileError
    when {
        error != null -> AccessResult("Защита профиля", error, failed = true) { fileError = null }
        feedback != null -> DecisionResult(feedback) { viewModel.dismissFeedback(session) }
    }

    LifecycleResumeEffect(viewModel) {
        securityEnabled = securityNotificationsEnabled()
        viewModel.refresh()
        onPauseOrDispose { }
    }

    DevicesScreen(
        status = state.status,
        busy = state.busy,
        error = state.error,
        sessionKey = remember(session) { Any() },
        frame = frame,
        securityEnabled = securityEnabled,
        showSystemSettings = WalletSpace.current == WalletSpace.Primary,
        onBack = onBack,
        refresh = { viewModel.refresh(it, session) },
        openReserve = openReserve,
        saveRecoveryFile = { createFile() },
        afterMerge = afterMerge,
        decideDevice = { request, approve -> viewModel.decideDevice(session, request, approve) },
        openSettings = {
            val intent = securityNotificationSettings()

            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        },
    )
}
