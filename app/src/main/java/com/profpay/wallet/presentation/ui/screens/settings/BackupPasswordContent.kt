package com.profpay.wallet.presentation.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.BackupLockState
import com.profpay.wallet.presentation.ui.feature.settings.BackupPasswordLock
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceNote
import com.profpay.wallet.presentation.ui.feature.settings.DeviceSheetIcon
import com.profpay.wallet.presentation.ui.feature.settings.RecoveryPasswordField
import com.profpay.wallet.presentation.ui.feature.settings.accentShortcut
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.settings.BackupState

private const val MIN_LENGTH = 15
private const val MAX_LENGTH = 128

private enum class Confirmation(
    val message: String,
) {
    Match("Пароли совпадают"),
    Mismatch("Пароли не совпадают"),
}

internal fun CharSequence.isValidBackupPassword(): Boolean = length in MIN_LENGTH..MAX_LENGTH && isNotBlank()

@Composable
internal fun CreateBackupPassword(
    state: BackupState,
    password: TextFieldState,
    repeated: TextFieldState,
    onSave: () -> Unit,
    onEditSelection: () -> Unit,
) {
    val compact = compactBackupLayout
    val next = remember { FocusRequester() }

    val length = password.text.length
    val valid = password.text.isValidBackupPassword()
    val blank = length > 0 && password.text.isBlank()
    val confirmation = when {
        repeated.text.isEmpty() -> null
        !password.text.contentEquals(repeated.text) -> Confirmation.Mismatch
        valid -> Confirmation.Match
        else -> null
    }

    val ready = confirmation == Confirmation.Match
    val blankMessage = if (blank) "Пароль не может состоять из пробелов" else null
    val mismatchMessage = if (confirmation == Confirmation.Mismatch) confirmation.message else null

    val target = if (state.drive) "копию с Google Диска" else "файл .ppwallet"
    BackupPasswordHeader(
        title = "Придумайте пароль",
        description = "Он понадобится, чтобы открыть $target.",
        lock = if (ready) BackupLockState.Confirmed else BackupLockState.Creating,
        compact = compact,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .securitySurface(20.dp)
            .padding(horizontal = 14.dp, vertical = if (compact) 11.dp else 15.dp),
    ) {
        RecoveryPasswordField(
            label = "Новый пароль",
            state = password,
            errorMessage = blankMessage,
            nextField = next,
            leadingIcon = R.drawable.pp_key,
            accepted = valid,
            enabled = !state.busy,
        )
        PasswordLength(length, valid, blankMessage)

        Spacer(Modifier.height(if (compact) 9.dp else 13.dp))
        RecoveryPasswordField(
            label = "Повторите пароль",
            state = repeated,
            errorMessage = mismatchMessage,
            modifier = Modifier.focusRequester(next),
            leadingIcon = R.drawable.pp_settings_lock,
            accepted = ready,
            enabled = !state.busy,
        )
        AnimatedContent(
            targetState = confirmation,
            transitionSpec = { fadeIn(tween(160, 60)) togetherWith fadeOut(tween(100)) },
            label = "Проверка совпадения паролей",
        ) { result ->
            if (result != null) PasswordFeedback(result.message, error = result == Confirmation.Mismatch)
        }
    }

    DeviceNote("ProfPay не сможет восстановить пароль. Храните его отдельно от файла.", warning = true)
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 6.dp)) {
        BackupPrimaryAction("Зашифровать и сохранить", enabled = ready && !state.busy, onClick = onSave) {
            Icon(painterResource(R.drawable.pp_settings_lock), null, Modifier.size(18.dp))
        }

        TextButton(onClick = onEditSelection, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Изменить состав", textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun UnlockBackupContent(state: BackupState, password: TextFieldState, onOpen: () -> Unit) {
    val focus = LocalFocusManager.current
    var forgotPassword by remember { mutableStateOf(false) }

    val length = password.text.length
    val error = when {
        state.busy -> null
        length == 0 -> state.error
        password.text.isBlank() -> "Пароль не может состоять из пробелов"
        else -> null
    }

    val source = if (state.drive) "копию на Google Диске" else "файл .ppwallet"
    BackupPasswordHeader(
        title = "Введите\nпароль",
        description = "Вы задали его, когда сохраняли $source.",
        lock = if (state.busy) BackupLockState.Opening else BackupLockState.Locked,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .securitySurface(20.dp)
            .padding(horizontal = 14.dp, vertical = 16.dp),
    ) {
        RecoveryPasswordField(
            label = "Пароль копии",
            state = password,
            errorMessage = error,
            leadingIcon = R.drawable.pp_key,
            enabled = !state.busy,
        )
        UnlockPasswordHint(length, error)

        Spacer(Modifier.height(17.dp))
        BackupPrimaryAction(
            title = if (state.busy) "Открываем копию…" else "Открыть копию",
            enabled = password.text.isValidBackupPassword(),
            busy = state.busy,
            onClick = onOpen,
        ) {
            if (state.busy) {
                CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            } else {
                Icon(painterResource(R.drawable.pp_recovery_unlock), null, Modifier.size(18.dp))
            }
        }
    }

    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
        BackupGroup {
            BackupRow(
                icon = R.drawable.pp_smart_help,
                title = "Забыли пароль?",
                detail = "Как восстановить доступ к кошельку",
                enabled = !state.busy,
            ) {
                focus.clearFocus()
                forgotPassword = true
            }
        }
    }

    if (forgotPassword) {
        BackupUnlockSheet(UnlockHelp.Forgotten, onDismiss = { forgotPassword = false })
    }
}

@Composable
private fun UnlockPasswordHint(length: Int, error: String?) {
    val colors = MaterialTheme.colorScheme
    val short = error == null && length in 1 until MIN_LENGTH

    AnimatedContent(
        targetState = error to short,
        transitionSpec = { fadeIn(tween(160, 50)) togetherWith fadeOut(tween(100)) },
        label = "Подсказка при открытии копии",
    ) { (problem, showLength) ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 11.dp, start = 2.dp, end = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!showLength) {
                Icon(
                    painterResource(if (problem != null) R.drawable.pp_profile_error else R.drawable.pp_security_emergency),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = if (problem != null) colors.error else colors.primary,
                )
            }

            val hint = if (showLength) "Минимум $MIN_LENGTH символов" else "Пароль проверяется на этом устройстве."
            Text(
                text = problem ?: hint,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelSmall,
                color = if (problem != null) colors.error else colors.onSurfaceVariant,
            )

            if (showLength) {
                Text(
                    "$length / $MAX_LENGTH",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BackupPasswordHeader(title: String, description: String, lock: BackupLockState, compact: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val accent = colors.accentShortcut
    val largeText = LocalDensity.current.fontScale > 1.2f
    val iconWidth = when {
        largeText -> 72.dp
        compact -> 89.dp
        else -> 108.dp
    }
    val vertical = if (compact) 7.dp else 11.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(23.dp))
            .backupSummaryBackground(colors.isGraphite)
            .heightIn(min = if (compact) 110.dp else 148.dp)
            .padding(start = 17.dp, end = 9.dp, top = vertical, bottom = vertical),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.widthIn(max = 190.dp),
                color = accent.title,
                style = if (largeText) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            )
            Text(
                description,
                style = MaterialTheme.typography.detail,
                color = accent.detail,
            )
        }

        BackupPasswordLock(lock, Modifier.width(iconWidth))
    }
}

@Composable
private fun PasswordLength(length: Int, valid: Boolean, error: String?) {
    val colors = MaterialTheme.colorScheme
    val progress = animateFloatAsState(
        targetValue = if (error == null) (length.toFloat() / MIN_LENGTH).coerceAtMost(1f) else 0f,
        animationSpec = tween(190),
        label = "Длина пароля копии",
    )
    val message = when {
        error != null -> error
        valid -> "Длина подходит"
        length == 0 -> "От $MIN_LENGTH до $MAX_LENGTH символов"
        else -> "Минимум $MIN_LENGTH символов"
    }

    Spacer(
        Modifier
            .padding(top = if (compactBackupLayout) 8.dp else 11.dp, start = 2.dp, end = 2.dp)
            .fillMaxWidth()
            .height(4.dp)
            .drawWithCache {
                val radius = CornerRadius(size.height / 2)
                val brush = Brush.horizontalGradient(listOf(colors.primary.copy(alpha = .8f), colors.primary))

                onDrawBehind {
                    drawRoundRect(colors.outlineVariant, cornerRadius = radius)
                    drawRoundRect(brush, size = size.copy(width = size.width * progress.value), cornerRadius = radius)
                }
            },
    )
    PasswordFeedback(message, error != null, length)
}

@Composable
private fun PasswordFeedback(message: String, error: Boolean, length: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val accepted = !error && (length == null || length >= MIN_LENGTH)
    val tint by animateColorAsState(
        targetValue = when {
            error -> colors.error
            accepted -> colors.greenColor
            else -> colors.onSurfaceVariant
        },
        animationSpec = tween(160),
        label = "Подсказка пароля",
    )

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = if (compactBackupLayout) 5.dp else 7.dp, start = 3.dp, end = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (error || accepted) {
            val icon = if (error) R.drawable.pp_profile_error else R.drawable.pp_check
            Icon(painterResource(icon), null, Modifier.size(15.dp), tint = tint)
        }

        Text(
            text = message,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
        )

        if (length != null) {
            Text(
                "$length / $MAX_LENGTH",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
internal fun BackupPasswordHelp(onDismiss: () -> Unit, onMore: () -> Unit) {
    DeviceAccessSheet(
        title = "Как выбрать пароль?",
        titleAlign = TextAlign.Center,
        onDismiss = onDismiss,
        illustration = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DeviceSheetIcon(R.drawable.pp_key)
            }
        },
    ) {
        Text(
            "Используйте от $MIN_LENGTH до $MAX_LENGTH символов. Подойдёт длинная фраза, которую вы больше нигде не используете.",
            textAlign = TextAlign.Center,
        )
        Text(
            "Храните пароль отдельно от копии. Тот, кто получит и файл, и пароль, сможет получить доступ к средствам.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        TextButton(onClick = onMore, modifier = Modifier.fillMaxWidth()) { Text("О резервных копиях") }
        BackupPrimaryAction("Понятно", enabled = true, onClick = onDismiss)
    }
}
