package com.profpay.feature.settings.presentation.security.recovery

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.profpay.core.security.lock.DocumentAccessExpired
import com.profpay.core.security.lock.WalletDocumentAccess.Request
import com.profpay.core.security.lock.WalletDocumentAccess.Session
import com.profpay.core.ui.documents.rememberDocumentLauncher
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.feature.settings.security.recovery.ProfileRecovery

@Composable
fun ProfileRecoveryFileRoute(
    recovery: ProfileRecovery,
    phase: ProfileRestoreState?,
    unlocked: Boolean,
    content: @Composable (openProfileFile: () -> Unit) -> Unit,
) {
    val documentAccess = recovery.documentAccess
    val resolver = LocalContext.current.contentResolver
    var pickedFile by remember(recovery) { mutableStateOf<Pair<Request, Uri>?>(null) }
    var fileSession by remember(recovery) { mutableStateOf<Session?>(null) }
    val picker = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())

    LaunchedEffect(pickedFile) {
        val file = pickedFile ?: return@LaunchedEffect
        val access = try {
            documentAccess.awaitSession(file.first)
        } catch (_: DocumentAccessExpired) {
            null
        }

        fileSession = access
        if (access != null) documentAccess.awaitInvalidation(access)

        pickedFile = null
        fileSession = null
    }

    val file = pickedFile
    val access = fileSession
    val canRecover = phase == ProfileRestoreState.DeviceApproval || phase == ProfileRestoreState.InvalidFile

    if (file != null && access != null && unlocked && canRecover && documentAccess.isCurrent(access)) {
        ProfileRecoveryFileDialog(fileToOpen = file.second, dismiss = { pickedFile = null }) { password ->
            pickedFile = null
            recovery.restoreFromFile(access, resolver, file.second, password)
        }
    }

    content(open@{
        val request = documentAccess.begin() ?: return@open

        try {
            picker.launch(
                arrayOf("application/octet-stream", "*/*"),
                onAbandoned = { documentAccess.cancel(request) },
            ) { uri ->
                if (documentAccess.returned(request)) {
                    fileSession = null
                    pickedFile = uri?.let { request to it }
                }
            }
        } catch (_: ActivityNotFoundException) {
            recovery.documentUnavailable()
        } catch (_: SecurityException) {
            recovery.documentUnavailable()
        }
    })
}
