package com.profpay.data.user.di

import com.profpay.core.network.client.RetrofitFactory
import com.profpay.data.user.api.PublicUserApi
import com.profpay.data.user.api.UserApi
import com.profpay.data.user.repository.AppStateRepositoryImpl
import com.profpay.data.user.repository.ProfileDeviceWalletAccessImpl
import com.profpay.data.user.repository.ProfileProtectionRepositoryImpl
import com.profpay.data.user.repository.ProfileRestoreRepositoryImpl
import com.profpay.data.user.repository.UserRepositoryImpl
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.ProfileProtectionRepository
import com.profpay.domain.user.repository.ProfileRestoreRepository
import com.profpay.domain.user.repository.UserRepository
import com.profpay.domain.user.usecase.ProfileDeviceWalletAccess
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class UserDataModule {

    @Binds
    abstract fun bindProfileDeviceWalletAccess(impl: ProfileDeviceWalletAccessImpl): ProfileDeviceWalletAccess

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindAppStateRepository(impl: AppStateRepositoryImpl): AppStateRepository

    @Binds
    abstract fun bindProfileRestoreRepository(impl: ProfileRestoreRepositoryImpl): ProfileRestoreRepository

    @Binds
    abstract fun bindProfileProtectionRepository(impl: ProfileProtectionRepositoryImpl): ProfileProtectionRepository

    companion object {

        /**
         * Публичный API — без авторизации кошельком.
         * Используется для: регистрации, проверки разрешений, принятия согласия.
         */
        @Provides
        @Singleton
        fun providePublicUserApi(factory: RetrofitFactory): PublicUserApi =
            factory.createPublicApi(PublicUserApi::class.java)

        /**
         * Защищённый API — с авторизацией кошельком.
         * Используется для: операций с Telegram, проверки существования пользователя.
         */
        @Provides
        @Singleton
        fun provideUserApi(factory: RetrofitFactory): UserApi =
            factory.createAuthenticatedApi(UserApi::class.java)
    }
}
