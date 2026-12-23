package com.profpay.feature.settings.presentation.backups

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.access.DeviceNote
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.backups.components.BackupAction
import com.profpay.feature.settings.presentation.backups.components.BackupGroup
import com.profpay.feature.settings.presentation.backups.components.BackupIntro
import com.profpay.feature.settings.presentation.backups.components.BackupRow
import com.profpay.feature.settings.presentation.backups.components.compactBackupLayout
import com.profpay.feature.settings.presentation.backups.create.CreateBackupContent
import com.profpay.feature.settings.presentation.backups.drive.DriveBackupContent
import com.profpay.feature.settings.presentation.backups.history.BackupLogContent
import com.profpay.feature.settings.presentation.backups.history.BackupVersions
import com.profpay.feature.settings.presentation.backups.history.RevokeBackup
import com.profpay.feature.settings.presentation.backups.home.BackupHome
import com.profpay.feature.settings.presentation.backups.model.BackupPage
import com.profpay.feature.settings.presentation.backups.model.BackupScreenEvent
import com.profpay.feature.settings.presentation.backups.model.BackupUiState
import com.profpay.feature.settings.presentation.backups.password.BackupPassword
import com.profpay.feature.settings.presentation.backups.restore.BackupRestoreContent
import com.profpay.feature.settings.presentation.backups.restore.BackupReview
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.security.components.SecurityFrame
import com.profpay.feature.settings.presentation.security.components.securityScroll
import com.profpay.core.ui.R as UiR

@Composable
fun WalletBackupScreen(
    state: BackupUiState,
    frame: SettingsFrame,
    onEvent: (BackupScreenEvent) -> Unit,
    onPassword: (CharArray) -> Unit,
    onSeed: () -> Unit,
    onBack: () -> Unit,
) {
    SecurityFrame(
        frame = frame,
        header = {
            BackupHeader(state, frame, onBack, onHelp = { onEvent(BackupScreenEvent.Show(BackupPage.Help)) })
        },
    ) { _, _, inset ->
        AnimatedContent(
            targetState = state,
            contentKey = { it.page },
            transitionSpec = {
                (fadeIn(tween(190)) + slideInHorizontally(tween(240)) { it / 12 }) togetherWith fadeOut(tween(125))
            },
            label = "Экраны резервных копий",
        ) { screen ->
            // Журнал прокручивается сам. У остальных страниц своя позиция прокрутки на время перехода.
            val journal = screen.page == BackupPage.Log
            val layout = if (journal) {
                Modifier.fillMaxWidth().padding(horizontal = inset)
            } else {
                val scroll = rememberScrollState()

                LaunchedEffect(screen.error) {
                    if (screen.page == BackupPage.Restore && screen.error != null) scroll.animateScrollTo(0)
                }

                Modifier.securityScroll(scroll, inset, frame.bottomPadding)
            }

            Column(
                modifier = layout.imePadding(),
                verticalArrangement = Arrangement.spacedBy(if (compactBackupLayout) 8.dp else 12.dp),
            ) {
                if (!journal && screen.page != BackupPage.Unlock && screen.error != null) {
                    DeviceNote(screen.error, warning = true)
                }

                if (screen.pendingSave && screen.page in listOf(BackupPage.Home, BackupPage.Drive, BackupPage.History)) {
                    DeviceNote(stringResource(R.string.backup_pending_save))
                }

                BackupContent(screen, onEvent, onPassword, onSeed, onBack, frame.bottomPadding)
            }
        }
    }
}

@Composable
private fun BackupContent(
    state: BackupUiState,
    onEvent: (BackupScreenEvent) -> Unit,
    onPassword: (CharArray) -> Unit,
    onSeed: () -> Unit,
    done: () -> Unit,
    bottomPadding: Dp,
) {
    val enabled = !state.busy

    when (state.page) {
        BackupPage.Home -> BackupHome(
            state = state,
            create = { onEvent(BackupScreenEvent.Create()) },
            show = { onEvent(BackupScreenEvent.Show(it)) },
            refresh = { onEvent(BackupScreenEvent.Refresh) },
        )

        BackupPage.Create -> CreateBackupContent(
            state = state,
            onToggle = { onEvent(BackupScreenEvent.SelectWallet(it)) },
            onToggleAll = { onEvent(BackupScreenEvent.ToggleAll) },
            onDestination = { onEvent(BackupScreenEvent.SelectDestination(it)) },
            onContinue = { onEvent(BackupScreenEvent.Show(BackupPage.Password)) },
        )

        BackupPage.Review -> BackupReview(state, onEvent)

        BackupPage.Password, BackupPage.Unlock, BackupPage.Verify -> {
            BackupPassword(state, onPassword) {
                if (state.page == BackupPage.Password) done() else onEvent(BackupScreenEvent.Show(BackupPage.Help))
            }
        }

        BackupPage.Restore -> BackupRestoreContent(onEvent, onSeed)

        BackupPage.Drive -> DriveBackupContent(
            state = state,
            onSave = { onEvent(BackupScreenEvent.Create(drive = true)) },
            onRestore = { onEvent(BackupScreenEvent.ChooseFile(drive = true)) },
            onConfigure = { onEvent(BackupScreenEvent.Create(drive = true, automatic = true)) },
            onDisable = { onEvent(BackupScreenEvent.DisableAutoBackup) },
            onHistory = { onEvent(BackupScreenEvent.Show(BackupPage.History)) },
        )

        BackupPage.History -> BackupVersions(state, onEvent)

        BackupPage.Log -> BackupLogContent(
            state = state,
            onRefresh = { onEvent(BackupScreenEvent.Refresh) },
            bottomPadding = bottomPadding,
        )

        BackupPage.Revoke -> RevokeBackup(
            state = state,
            onRevoke = { onEvent(BackupScreenEvent.Revoke) },
            onBack = done,
        )

        BackupPage.Help -> {
            BackupGroup(stringResource(R.string.backup_about_restore)) {
                BackupRow(
                    UiR.drawable.pp_ui_wallet,
                    stringResource(R.string.backup_about_wallet),
                    stringResource(R.string.backup_about_wallet_hint),
                )
                BackupRow(
                    UiR.drawable.pp_ui_shield,
                    stringResource(R.string.backup_about_profile),
                    stringResource(R.string.backup_about_profile_hint),
                )
                BackupRow(
                    UiR.drawable.pp_ui_vault,
                    stringResource(R.string.backup_reserve),
                    stringResource(R.string.backup_about_reserve_hint),
                )
            }
            DeviceNote(stringResource(R.string.backup_about_forgotten), true)
            BackupAction(stringResource(R.string.backup_understood), enabled, onClick = done)
        }

        BackupPage.Saved, BackupPage.Restored, BackupPage.Checked, BackupPage.Revoked -> {
            val message = when (state.page) {
                BackupPage.Restored -> stringResource(R.string.backup_result_restored)
                BackupPage.Checked -> if (state.file?.revoked == true) {
                    stringResource(R.string.backup_result_revoked_copy)
                } else {
                    stringResource(R.string.backup_result_verified)
                }
                BackupPage.Revoked -> stringResource(R.string.backup_result_revoked)
                else -> stringResource(R.string.backup_result_saved)
            }
            BackupIntro(stringResource(state.page.title), message)
            BackupAction(stringResource(R.string.backup_done), enabled, onClick = done)
        }
    }
}
