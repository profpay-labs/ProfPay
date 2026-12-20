package com.profpay.wallet.presentation.ui.feature.settings

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.SecureFlagPolicy
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.security.ProfileRecoveryFile.Companion.MAX_PASSWORD
import com.profpay.wallet.security.ProfileRecoveryFile.Companion.MIN_PASSWORD
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileRecoveryFileDialog(
    dismiss: () -> Unit,
    fileToOpen: Uri? = null,
    replacing: Boolean = false,
    confirm: (CharArray) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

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
            val resolver = LocalContext.current.contentResolver
            val fileName by produceState<String?>(null, fileToOpen) {
                if (fileToOpen != null) {
                    value = withContext(Dispatchers.IO) { resolver.displayName(fileToOpen) }
                }
            }

            ProfileRecoveryFileContent(
                fileName = if (fileToOpen == null) null else fileName ?: "Резервный файл",
                replacing = replacing,
                dismiss = dismiss,
                confirm = confirm,
            )
        }
    }
}

private fun ContentResolver.displayName(uri: Uri): String? {
    try {
        query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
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

@Composable
internal fun ProfileRecoveryFileContent(
    fileName: String?,
    replacing: Boolean,
    dismiss: () -> Unit,
    confirm: (CharArray) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val screen = LocalConfiguration.current
    val compact = screen.screenWidthDp < 350 || screen.screenHeightDp < 620
    val margin = if (compact) 14.dp else 19.dp
    val creating = fileName == null
    val focus = LocalFocusManager.current
    val repeatFocus = remember { FocusRequester() }

    // Не сохраняем пароль в Bundle при пересоздании экрана.
    val password = remember { TextFieldState() }
    val repeated = remember { TextFieldState() }

    DisposableEffect(Unit) {
        onDispose {
            password.clearText()
            repeated.clearText()
        }
    }

    val length = password.text.length
    val error = when {
        length == 0 -> null
        length < MIN_PASSWORD -> "Нужно хотя бы $MIN_PASSWORD символов"
        password.text.isBlank() -> "Пароль не может состоять из пробелов"
        else -> null
    }

    val matches = password.text.contentEquals(repeated.text)
    val mismatch = if (repeated.text.isNotEmpty() && !matches) "Пароли не совпадают. Повторите ввод." else null
    val ready = length > 0 && error == null && (!creating || matches)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState())
            .padding(start = margin, end = margin, top = 11.dp, bottom = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        RecoveryFileHeader(fileName, compact, dismiss)

        RecoveryPasswordField(
            label = if (creating) "Новый пароль" else "Пароль от файла",
            state = password,
            errorMessage = error,
            nextField = if (creating) repeatFocus else null,
        )
        AnimatedVisibility(creating || error != null) {
            PasswordStatus(error, length)
        }

        if (creating) {
            Spacer(Modifier.height(12.dp))
            RecoveryPasswordField(
                label = "Повторите пароль",
                state = repeated,
                errorMessage = mismatch,
                modifier = Modifier.focusRequester(repeatFocus),
            )
            AnimatedVisibility(repeated.text.isNotEmpty() && (mismatch != null || ready)) {
                PasswordStatus(mismatch)
            }
            Spacer(Modifier.height(if (compact) 10.dp else 15.dp))
        } else {
            ForgotPasswordHint()
        }

        when {
            !creating -> DeviceNote("Файл действует один раз. После восстановления создайте новый.", warning = true)
            replacing -> DeviceNote("После сохранения нового файла прежний перестанет действовать.", warning = true)
            else -> StorageReminder()
        }

        Spacer(Modifier.height(if (compact) 12.dp else 17.dp))
        Button(
            enabled = ready,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            shape = RoundedCornerShape(16.dp),
            onClick = {
                val text = password.text
                if (text.isEmpty()) return@Button

                val entered = CharArray(text.length) { text[it] }
                password.clearText()
                repeated.clearText()
                focus.clearFocus()
                confirm(entered)
            },
        ) {
            val icon = if (creating) R.drawable.pp_download else R.drawable.pp_recovery_unlock
            Icon(painterResource(icon), null, Modifier.size(19.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                text = if (creating) "Сохранить файл" else "Восстановить доступ",
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }

        TextButton(onClick = dismiss, modifier = Modifier.fillMaxWidth()) {
            Text("Отмена", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecoveryFileHeader(fileName: String?, compact: Boolean, dismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val creating = fileName == null

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.size(36.dp, 4.dp).background(colors.outlineVariant, CircleShape))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            RecoveryFileArt(open = !creating, modifier = Modifier.padding(top = 5.dp).width(if (compact) 118.dp else 181.dp))
            IconButton(onClick = dismiss, modifier = Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-4).dp)) {
                Icon(
                    painterResource(R.drawable.pp_close),
                    contentDescription = "Закрыть",
                    modifier = Modifier.size(30.dp).background(colors.surfaceContainerHigh, CircleShape).padding(6.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }

        Text(
            text = if (creating) "Защитите файл паролем" else "Откройте резервный файл",
            modifier = Modifier.padding(top = 7.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontSize = if (compact) 20.sp else 22.sp,
            textAlign = TextAlign.Center,
            color = colors.onSurface,
        )

        if (fileName != null) {
            Row(
                modifier = Modifier
                    .padding(top = 11.dp)
                    .background(colors.primaryContainer, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.pp_device_recovery_file), null, Modifier.size(17.dp), tint = colors.primary)
                Text(
                    fileName,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = 13.sp,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            text = when {
                !creating -> "Введите пароль, который вы задали при создании файла."
                compact -> "Задайте пароль для входа без старого телефона. PIN-код не подойдёт."
                else -> "Придумайте отдельный пароль для входа без старого телефона. PIN-код не подойдёт."
            },
            modifier = Modifier.padding(top = 9.dp, bottom = if (compact) 11.dp else 17.dp),
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            color = colors.onSurfaceVariant,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PasswordStatus(error: String?, length: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val color = when {
        error != null -> colors.error
        length == 0 -> colors.onSurfaceVariant
        else -> colors.greenColor
    }
    val message = error ?: if (length == null) "Пароли совпадают" else "Минимум $MIN_PASSWORD символов"

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 7.dp, start = 3.dp, end = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = if (error == null && length != 0) R.drawable.pp_check else R.drawable.pp_profile_error
        Icon(painterResource(icon), null, Modifier.size(15.dp), tint = color)
        Text(message, Modifier.weight(1f), color = color, style = MaterialTheme.typography.labelLarge, lineHeight = 17.sp)

        if (length != null) {
            Text("$length / $MAX_PASSWORD", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ForgotPasswordHint() {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(220), label = "ForgotPassword")

    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().semantics { stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто" },
        contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Забыли пароль?", style = MaterialTheme.typography.bodySmall, fontSize = 13.sp)
            Icon(painterResource(R.drawable.pp_down), null, Modifier.size(19.dp).graphicsLayer { rotationZ = angle })
        }
    }

    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(tween(220), expandFrom = Alignment.Top) + fadeIn(tween(160)),
        exit = shrinkVertically(tween(200), shrinkTowards = Alignment.Top) + fadeOut(tween(130)),
    ) {
        Text(
            text = "Если у вас остался доверенный телефон, закройте это окно и подтвердите запрос на нём в разделе «Активные устройства».",
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 13.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun StorageReminder() {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier.fillMaxWidth().background(colors.primaryContainer, RoundedCornerShape(15.dp)).padding(13.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(painterResource(R.drawable.pp_shield), null, Modifier.size(18.dp), tint = colors.primary)
        Text(
            "Храните файл, пароль и seed-фразу отдельно друг от друга.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onPrimaryContainer,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}
