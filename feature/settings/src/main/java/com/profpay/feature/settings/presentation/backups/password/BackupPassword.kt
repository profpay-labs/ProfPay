package com.profpay.feature.settings.presentation.backups.password

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.core.ui.components.access.SecurePasswordField
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupIntro
import com.profpay.feature.settings.presentation.backups.components.BackupLink
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupUiState

@Composable
fun BackupPassword(state: BackupUiState, confirm: (CharArray) -> Unit, link: () -> Unit) {
    val creating = state.page == BackupPage.Password
    val focus = LocalFocusManager.current

    // Пароли живут только на этом экране и не попадают в сохранённое состояние Android.
    val password = remember(state.page) { TextFieldState() }
    val repeated = remember(state.page) { TextFieldState() }

    DisposableEffect(password, repeated) {
        onDispose {
            password.clearText()
            repeated.clearText()
        }
    }

    fun submit() {
        val text = password.text
        if (state.busy || !text.isValidBackupPassword() || (creating && !text.contentEquals(repeated.text))) return

        val secret = CharArray(text.length) { text[it] }
        password.clearText()
        repeated.clearText()
        focus.clearFocus()

        confirm(secret)
    }

    if (creating) {
        CreateBackupPassword(state, password, repeated, onSave = ::submit, onEditSelection = link)
    } else if (state.page == BackupPage.Unlock) {
        UnlockBackupContent(state, password, onOpen = ::submit)
    } else {
        BackupIntro(
            stringResource(R.string.backup_password_enter),
            stringResource(R.string.backup_password_verify_hint),
        )
        SecurePasswordField(stringResource(R.string.backup_page_password), password, null, MAX_BACKUP_PASSWORD_LENGTH)
        DeviceNote(stringResource(R.string.backup_password_verify_notice), true)

        BackupAction(
            stringResource(R.string.backup_password_verify),
            !state.busy && password.text.isValidBackupPassword(),
            onClick = ::submit,
        )
        BackupLink(stringResource(R.string.backup_password_forgotten), link)
    }
}
