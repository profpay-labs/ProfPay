package com.profpay.data.contract.di

import com.profpay.core.network.client.RetrofitFactory
import com.profpay.data.contract.api.ContractApi
import com.profpay.data.contract.operation.ContractDeploymentImpl
import com.profpay.data.contract.operation.DealOperationsImpl
import com.profpay.data.contract.repository.ContractOverviewReaderImpl
import com.profpay.data.contract.repository.ContractRepositoryImpl
import com.profpay.data.contract.repository.DealsStore
import com.profpay.domain.contract.operation.ContractDeployment
import com.profpay.domain.contract.operation.DealOperations
import com.profpay.domain.contract.repository.ContractOverviewReader
import com.profpay.domain.contract.repository.ContractRepository
import com.profpay.domain.contract.repository.DealsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object ContractApiModule {

    @Provides
    @Singleton
    fun provideContractApi(factory: RetrofitFactory): ContractApi =
        factory.createAuthenticatedApi(ContractApi::class.java)
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ContractRepositoryModule {

    @Binds
    abstract fun bindContractOverviewReader(impl: ContractOverviewReaderImpl): ContractOverviewReader

    @Binds
    @Singleton
    abstract fun bindContractRepository(impl: ContractRepositoryImpl): ContractRepository

    @Binds
    abstract fun bindDealsRepository(store: DealsStore): DealsRepository

    @Binds
    abstract fun bindContractDeployment(impl: ContractDeploymentImpl): ContractDeployment

    @Binds
    abstract fun bindDealOperations(impl: DealOperationsImpl): DealOperations
}
