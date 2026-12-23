package com.profpay.feature.onboarding.presentation.model

import com.profpay.domain.user.repository.ProfileMergeOffer
import com.profpay.domain.user.repository.RestoreAdmission

sealed interface WalletCreationState {
    data object Ready : WalletCreationState

    data object Saving : WalletCreationState

    data object Cancelled : WalletCreationState

    class MergeRequired(
        val address: String,
        val offer: ProfileMergeOffer
    ) : WalletCreationState

    data class Saved(
        val needsSelection: Boolean,
        val offerRecoveryFile: Boolean = false,
    ) : WalletCreationState

    // У каждой попытки свой ползунок, даже если подряд пришли одинаковые ошибки.
    class Failed(
        val title: String,
        val message: String,
        val retryable: Boolean = false,
        val profileAdmission: RestoreAdmission? = null,
        val allowRecoveryFile: Boolean = true,
        val mergeApproval: Boolean = false,
        val filePickerFailed: Boolean = false,
    ) : WalletCreationState {
        val canOpenRecoveryFile: Boolean
            get() = retryable && allowRecoveryFile && profileAdmission != null && profileAdmission != RestoreAdmission.Denied
    }
}
