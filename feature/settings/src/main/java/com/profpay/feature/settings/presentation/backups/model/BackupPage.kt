package com.profpay.feature.settings.presentation.backups.model

import androidx.annotation.StringRes
import com.profpay.feature.settings.R

enum class BackupPage(@param:StringRes val title: Int) {
    Home(R.string.backup_page_home),
    Create(R.string.backup_page_create),
    Password(R.string.backup_page_password),
    Restore(R.string.backup_page_restore),
    Unlock(R.string.backup_page_unlock),
    Review(R.string.backup_page_review),
    Drive(R.string.backup_page_drive),
    History(R.string.backup_page_history),
    Log(R.string.backup_page_log),
    Help(R.string.backup_page_help),
    Revoke(R.string.backup_page_revoke),
    Verify(R.string.backup_page_verify),
    Saved(R.string.backup_page_saved),
    Restored(R.string.backup_page_restored),
    Checked(R.string.backup_page_checked),
    Revoked(R.string.backup_page_revoked),
}
