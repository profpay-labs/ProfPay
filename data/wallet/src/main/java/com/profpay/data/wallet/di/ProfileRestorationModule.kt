package com.profpay.data.wallet.di

import com.profpay.core.common.di.IoDispatcher
import com.profpay.core.security.lock.AppLockManager
import com.profpay.core.security.profile.ProfileSynchronization
import com.profpay.data.wallet.security.WalletOwnershipProofs
import com.profpay.data.wallet.security.WalletProfileSynchronization
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.user.repository.ProfileMergeJournal
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.UserAgreement
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.wallet.repository.WalletCreationRepository
import com.profpay.domain.wallet.repository.WalletEnrollment
import com.profpay.domain.wallet.repository.local.AddressLocalRepository
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.usecase.ProfileOwnership
import com.profpay.domain.wallet.usecase.RestoreLocalProfile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher

@Module
@InstallIn(SingletonComponent::class)
internal object ProfileRestorationModule {
    @Provides
    @Singleton
    fun restoreLocalProfile(
        installation: InstallationEnrollment,
        state: AppStateRepository,
        storage: WalletCreationRepository,
        profiles: ProfileLocalRepository,
        addresses: AddressLocalRepository,
        reserve: CentralAddressLocalRepository,
        remote: ProfileRestoreRepository,
        ownership: WalletOwnershipProofs,
        lock: AppLockManager,
        agreement: UserAgreement,
        @IoDispatcher io: CoroutineDispatcher,
        attempts: ProfileMergeJournal,
    ): RestoreLocalProfile = RestoreLocalProfile(
        installation, state, storage, profiles, addresses, reserve, remote, ownership,
        { check(!lock.requiresUnlock()) }, agreement, io, attempts,
    )

    @Provides
    fun profileOwnership(proofs: WalletOwnershipProofs): ProfileOwnership = proofs

    @Provides
    fun walletEnrollment(restore: RestoreLocalProfile): WalletEnrollment = restore

    @Provides
    fun profileSynchronization(restore: WalletProfileSynchronization): ProfileSynchronization = restore
}
