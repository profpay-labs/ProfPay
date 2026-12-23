package com.profpay.data.config.di

import com.profpay.core.network.client.RetrofitFactory
import com.profpay.data.config.api.ConfigApi
import com.profpay.data.config.repository.AutoAmlSettingsRepositoryImpl
import com.profpay.data.config.repository.BiometricSettingsRepositoryImpl
import com.profpay.data.config.repository.ConfigRepositoryImpl
import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.domain.config.repository.BiometricSettingsRepository
import com.profpay.domain.config.repository.ConfigRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object AmlApiModule {

    @Provides
    @Singleton
    fun provideConfigApi(factory: RetrofitFactory): ConfigApi =
        factory.createAuthenticatedApi(ConfigApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ConfigRepositoryModule {
    @Binds
    @Singleton
    abstract fun bindBiometricSettings(impl: BiometricSettingsRepositoryImpl): BiometricSettingsRepository

    @Binds
    @Singleton
    abstract fun bindConfigRepository(impl: ConfigRepositoryImpl): ConfigRepository

    @Binds
    @Singleton
    abstract fun bindAutoAmlSettings(impl: AutoAmlSettingsRepositoryImpl): AutoAmlSettingsRepository
}
