package com.profpay.data.user.di

import com.profpay.data.user.local.InstallationEnrollmentStore
import com.profpay.data.user.local.ProfileMergeAttempts
import com.profpay.data.user.local.UserAgreementPreferences
import com.profpay.domain.user.repository.InstallationEnrollment
import com.profpay.domain.user.repository.ProfileMergeJournal
import com.profpay.domain.user.repository.UserAgreement
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal interface EnrollmentModule {
    @Binds
    fun installation(store: InstallationEnrollmentStore): InstallationEnrollment

    @Binds
    fun agreement(store: UserAgreementPreferences): UserAgreement

    @Binds
    fun mergeJournal(store: ProfileMergeAttempts): ProfileMergeJournal
}
