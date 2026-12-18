package com.profpay.data.user.repository

import com.profpay.core.database.dao.ProfileDao
import com.profpay.core.database.dao.wallet.WalletProfileDao
import com.profpay.core.database.entities.ProfileEntity
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppStateRepositoryImpl @Inject constructor(
    private val profileDao: ProfileDao,
    private val walletProfileDao: WalletProfileDao,
) : AppStateRepository {

    override suspend fun getAppState(): AppState =
        toAppState(profileDao.getProfile(), walletProfileDao.getWalletsCount())

    override fun observeAppState(): Flow<AppState> =
        combine(profileDao.observeProfile(), walletProfileDao.observeWalletsCount(), ::toAppState)

    private fun toAppState(profile: ProfileEntity?, walletCount: Int): AppState {
        val userId = profile?.userId
        val appId = profile?.appId
        if (userId != null && !appId.isNullOrBlank()) {
            return AppState.Registered(userId, appId, walletCount)
        }
        return if (walletCount > 0) AppState.NeedsProfileRestore else AppState.NotRegistered
    }
}
