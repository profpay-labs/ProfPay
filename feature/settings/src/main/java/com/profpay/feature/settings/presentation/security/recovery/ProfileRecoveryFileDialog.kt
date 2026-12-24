package com.profpay.feature.settings.presentation.security.recovery

import android.content.ContentResolver
import android.net.Uri
import android.os.CancellationSignal
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import com.profpay.core.security.profile.ProfileRecoveryFile.Companion.MAX_PASSWORD
import com.profpay.core.security.profile.ProfileRecoveryFile.Companion.MIN_PASSWORD
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileRecoveryFileDialog(
    dismiss: () -> Unit,
    fileToOpen: Uri? = null,
    replacing: Boolean = false,
    confirm: (CharArray) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val resolver = LocalContext.current.contentResolver

    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetDefaults.properties(securePolicy = SecureFlagPolicy.SecureOn),
        containerColor = colors.surface,
        scrimColor = if (colors.isGraphite) Color(0xA6040810) else Color(0x80081731),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        dragHandle = null,
        tonalElevation = 0.dp,
    ) {
        key(fileToOpen) {
            val fileName by produceState<String?>(null, fileToOpen) {
                if (fileToOpen != null) {
                    value = resolver.displayName(fileToOpen)
                }
            }

            ProfileRecoveryFileScreen(
                fileName = if (fileToOpen == null) null else fileName ?: "Резервный файл",
                replacing = replacing,
                minLength = MIN_PASSWORD,
                maxLength = MAX_PASSWORD,
                dismiss = dismiss,
                confirm = confirm,
            )
        }
    }
}

private suspend fun ContentResolver.displayName(uri: Uri): String? = withContext(Dispatchers.IO) {
    suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        if (!continuation.isActive) return@suspendCancellableCoroutine

        continuation.resume(queryDisplayName(uri, signal))
    }
}

private fun ContentResolver.queryDisplayName(uri: Uri, signal: CancellationSignal): String? {
    try {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, signal)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column < 0 || !cursor.moveToFirst()) return null

            val name = cursor.getString(column)?.take(255)?.trim()

            return name?.takeIf { it.isNotBlank() }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) {
        // Провайдер может разрешить чтение файла без доступа к метаданным.
        return null
    }

    return null
}
