package com.profpay.feature.settings.presentation.backups

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceAccessSheet
import com.profpay.core.ui.components.navigation.BackTitleBar
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupLink
import com.profpay.feature.settings.presentation.backups.history.BackupLogHelpSheet
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.backups.password.BackupPasswordHelp
import com.profpay.feature.settings.presentation.backups.password.BackupUnlockSheet
import com.profpay.feature.settings.presentation.backups.password.UnlockHelp
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.core.ui.R as UiR

@Composable
fun BackupHeader(
    state: BackupUiState,
    frame: SettingsFrame,
    onBack: () -> Unit,
    onHelp: () -> Unit,
) {
    val showHelp = state.page != BackupPage.Help && state.page != BackupPage.Restored
    val focus = LocalFocusManager.current
    var showPageHelp by remember(state.page) { mutableStateOf(false) }

    fun more() {
        showPageHelp = false
        onHelp()
    }

    Box(Modifier.fillMaxWidth()) {
        BackTitleBar(
            title = stringResource(state.page.title),
            onBack = onBack,
            contentColor = MaterialTheme.colorScheme.onBackground,
            hasConnectionIssue = frame.hasConnectionIssue,
            connectionIndicator = { frame.connectionIndicator(it, true) },
        )

        if (showHelp && !frame.hasConnectionIssue) {
            IconButton(
                onClick = {
                    when (state.page) {
                        BackupPage.Unlock -> {
                            focus.clearFocus()
                            showPageHelp = true
                        }

                        BackupPage.Create, BackupPage.Log, BackupPage.Password -> showPageHelp = true
                        else -> onHelp()
                    }
                },
                enabled = !state.busy,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
            ) {
                Icon(
                    painterResource(UiR.drawable.pp_ui_smart_help),
                    stringResource(R.string.backup_help),
                    Modifier.size(22.dp),
                )
            }
        }
    }

    if (state.busy && state.page != BackupPage.Unlock) LinearProgressIndicator(Modifier.fillMaxWidth())

    if (showPageHelp && state.page == BackupPage.Log) {
        BackupLogHelpSheet(onDismiss = { showPageHelp = false }, onMore = ::more)
    } else if (showPageHelp && state.page == BackupPage.Password) {
        BackupPasswordHelp(onDismiss = { showPageHelp = false }, onMore = ::more)
    } else if (showPageHelp && state.page == BackupPage.Unlock) {
        BackupUnlockSheet(UnlockHelp.Password, onDismiss = { showPageHelp = false })
    } else if (showPageHelp) {
        DeviceAccessSheet(stringResource(R.string.backup_contents_help), onDismiss = { showPageHelp = false }) {
            Text(stringResource(R.string.backup_contents_wallets))
            if (state.reserve != null) {
                Text(stringResource(R.string.backup_contents_reserve))
            }

            val storage = when {
                state.automatic -> stringResource(R.string.backup_contents_drive_slots)
                state.drive -> stringResource(R.string.backup_contents_drive_picker)
                else -> stringResource(R.string.backup_contents_file_picker)
            }
            Text(stringResource(R.string.backup_contents_file_and_password, storage))

            BackupAction(stringResource(R.string.backup_understood), enabled = true) { showPageHelp = false }
            BackupLink(stringResource(R.string.backup_page_help), ::more)
        }
    }
}
