package com.profpay.feature.settings.presentation.backups.password

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.core.ui.components.access.DeviceSheetIcon
import com.profpay.core.ui.components.access.SecurePasswordField
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupGroup
import com.profpay.feature.settings.presentation.backups.components.BackupPrimaryAction
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.components.backupSummaryBackground
import com.profpay.feature.settings.presentation.backups.components.compactBackupLayout
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.security.components.accentShortcut
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

private const val MIN_LENGTH = 15
internal const val MAX_BACKUP_PASSWORD_LENGTH = 128

private enum class Confirmation(
    @param:StringRes val message: Int,
) {
    Match(R.string.backup_password_match),
    Mismatch(R.string.backup_password_mismatch),
}

internal fun CharSequence.isValidBackupPassword(): Boolean = length in MIN_LENGTH..MAX_BACKUP_PASSWORD_LENGTH && isNotBlank()

@Composable
internal fun CreateBackupPassword(
    state: BackupUiState,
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
    val blankMessage = if (blank) stringResource(R.string.backup_password_blank) else null
    val mismatchMessage = if (confirmation == Confirmation.Mismatch) stringResource(confirmation.message) else null

    val target = if (state.drive) stringResource(R.string.backup_password_target_drive) else stringResource(R.string.backup_password_target_file)
    BackupPasswordHeader(
        title = stringResource(R.string.backup_password_create),
        description = stringResource(R.string.backup_password_target_hint, target),
        lock = if (ready) BackupLockState.Confirmed else BackupLockState.Creating,
        compact = compact,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .securitySurface(20.dp)
            .padding(horizontal = 14.dp, vertical = if (compact) 11.dp else 15.dp),
    ) {
        SecurePasswordField(
            maxLength = MAX_BACKUP_PASSWORD_LENGTH,
            label = stringResource(R.string.backup_password_new),
            state = password,
            errorMessage = blankMessage,
            nextField = next,
            leadingIcon = UiR.drawable.pp_ui_key,
            accepted = valid,
            enabled = !state.busy,
        )
        PasswordLength(length, valid, blankMessage)

        Spacer(Modifier.height(if (compact) 9.dp else 13.dp))
        SecurePasswordField(
            maxLength = MAX_BACKUP_PASSWORD_LENGTH,
            label = stringResource(R.string.backup_password_repeat),
            state = repeated,
            errorMessage = mismatchMessage,
            modifier = Modifier.focusRequester(next),
            leadingIcon = UiR.drawable.pp_ui_settings_lock,
            accepted = ready,
            enabled = !state.busy,
        )
        AnimatedContent(
            targetState = confirmation,
            transitionSpec = { fadeIn(tween(160, 60)) togetherWith fadeOut(tween(100)) },
            label = "Проверка совпадения паролей",
        ) { result ->
            if (result != null) PasswordFeedback(stringResource(result.message), error = result == Confirmation.Mismatch)
        }
    }

    DeviceNote(stringResource(R.string.backup_password_keep_separate), warning = true)
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 6.dp)) {
        BackupPrimaryAction(
            stringResource(R.string.backup_password_save),
            enabled = ready && !state.busy,
            onClick = onSave,
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_settings_lock), null, Modifier.size(18.dp))
        }

        TextButton(onClick = onEditSelection, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.backup_password_edit_selection), textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun UnlockBackupContent(state: BackupUiState, password: TextFieldState, onOpen: () -> Unit) {
    val focus = LocalFocusManager.current
    var forgotPassword by remember { mutableStateOf(false) }

    val length = password.text.length
    val error = when {
        state.busy -> null
        length == 0 -> state.error
        password.text.isBlank() -> stringResource(R.string.backup_password_blank)
        else -> null
    }

    val source = if (state.drive) stringResource(R.string.backup_password_source_drive) else stringResource(R.string.backup_password_target_file)
    BackupPasswordHeader(
        title = stringResource(R.string.backup_password_enter_stacked),
        description = stringResource(R.string.backup_password_source_hint, source),
        lock = if (state.busy) BackupLockState.Opening else BackupLockState.Locked,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .securitySurface(20.dp)
            .padding(horizontal = 14.dp, vertical = 16.dp),
    ) {
        SecurePasswordField(
            maxLength = MAX_BACKUP_PASSWORD_LENGTH,
            label = stringResource(R.string.backup_page_password),
            state = password,
            errorMessage = error,
            leadingIcon = UiR.drawable.pp_ui_key,
            enabled = !state.busy,
        )
        UnlockPasswordHint(length, error)

        Spacer(Modifier.height(17.dp))
        BackupPrimaryAction(
            title = if (state.busy) stringResource(R.string.backup_password_opening) else stringResource(R.string.backup_page_unlock),
            enabled = password.text.isValidBackupPassword(),
            busy = state.busy,
            onClick = onOpen,
        ) {
            if (state.busy) {
                CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
            } else {
                Icon(painterResource(UiR.drawable.pp_ui_recovery_unlock), null, Modifier.size(18.dp))
            }
        }
    }

    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
        BackupGroup {
            BackupRow(
                icon = UiR.drawable.pp_ui_smart_help,
                title = stringResource(R.string.backup_password_forgotten),
                detail = stringResource(R.string.backup_password_forgotten_hint),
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
                    painterResource(if (problem != null) UiR.drawable.pp_ui_profile_error else UiR.drawable.pp_ui_security_emergency),
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = if (problem != null) colors.error else colors.primary,
                )
            }

            val hint = if (showLength) stringResource(R.string.backup_password_minimum, MIN_LENGTH) else stringResource(R.string.backup_password_checked_on_device)
            Text(
                text = problem ?: hint,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.labelSmall,
                color = if (problem != null) colors.error else colors.onSurfaceVariant,
            )

            if (showLength) {
                Text(
                    "$length / $MAX_BACKUP_PASSWORD_LENGTH",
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
        valid -> stringResource(R.string.backup_password_valid_length)
        length == 0 -> stringResource(R.string.backup_password_limits, MIN_LENGTH, MAX_BACKUP_PASSWORD_LENGTH)
        else -> stringResource(R.string.backup_password_minimum, MIN_LENGTH)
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
            val icon = if (error) UiR.drawable.pp_ui_profile_error else UiR.drawable.pp_ui_check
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
                "$length / $MAX_BACKUP_PASSWORD_LENGTH",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
internal fun BackupPasswordHelp(onDismiss: () -> Unit, onMore: () -> Unit) {
    DeviceAccessSheet(
        title = stringResource(R.string.backup_password_help),
        titleAlign = TextAlign.Center,
        onDismiss = onDismiss,
        illustration = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DeviceSheetIcon(UiR.drawable.pp_ui_key)
            }
        },
    ) {
        Text(
            stringResource(R.string.backup_password_help_limits, MIN_LENGTH, MAX_BACKUP_PASSWORD_LENGTH),
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.backup_password_access_hint),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        TextButton(
            onClick = onMore,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.backup_page_help)) }
        BackupPrimaryAction(stringResource(R.string.backup_understood), enabled = true, onClick = onDismiss)
    }
}
