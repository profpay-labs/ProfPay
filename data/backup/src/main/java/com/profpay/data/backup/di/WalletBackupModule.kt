package com.profpay.data.backup.di

import com.profpay.core.security.backup.ActiveWalletBackupSync
import com.profpay.core.security.backup.WalletBackupOperations
import com.profpay.data.backup.WalletBackupOperationsImpl
import com.profpay.data.backup.WalletBackups
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.components.ViewModelComponent
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(ViewModelComponent::class)
internal interface WalletBackupModule {
    @Binds
    fun bindBackupOperations(implementation: WalletBackupOperationsImpl): WalletBackupOperations
}

@Module
@InstallIn(SingletonComponent::class)
internal interface BackupSynchronizationModule {
    @Binds
    fun bindBackupSync(implementation: WalletBackups): ActiveWalletBackupSync
}
