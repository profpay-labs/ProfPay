package com.profpay.feature.contract.presentation.overview

import androidx.lifecycle.viewModelScope
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.domain.contract.model.UserTier
import com.profpay.domain.contract.operation.DealOperationResult
import com.profpay.domain.contract.operation.DealOperations
import com.profpay.domain.contract.repository.DealsRepository
import com.profpay.domain.contract.repository.SmartContractLocalRepository
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.feature.contract.presentation.deal.ContractModalState
import com.profpay.feature.contract.presentation.deal.SmartContractButtonType
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GetSmartContractViewModelTest {
    @Test
    fun readsCardsAndRefreshesOnReconnectAndAfterAnAction() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val connection = MutableStateFlow(ConnectionState(internet = false))
        val profile = MutableStateFlow<AppState>(AppState.NotRegistered)
        val tier = UserTier("Standard", "standard", 1)
        val buyer = DealParticipant(7, 101, "buyer", "buyer-address", tier)
        val seller = DealParticipant(8, 102, "seller", "seller-address", tier)
        val deal = Deal(19, 0, 5, "contract-address", 100, buyer, seller, emptyList(), null, null)
        val cached = MutableStateFlow(listOf(deal))
        val repository = mockk<DealsRepository> {
            every { deals } returns cached
            coEvery { refresh() } returns Result.success(Unit)
        }
        val actions = mockk<DealOperations> {
            coEvery { reject(deal) } returns DealOperationResult.ACCEPTED
        }

        Dispatchers.setMain(dispatcher)
        val model = GetSmartContractViewModel(
            dealsRepository = repository,
            deployment = mockk(),
            dealOperations = actions,
            addressLocalRepository = mockk(),
            smartContractLocalRepository = mockk<SmartContractLocalRepository> {
                every { observe() } returns flowOf(null)
            },
            walletProfiles = mockk<WalletProfileLocalRepository> {
                coEvery { getNameById(1L) } returns null
            },
            overviewReader = mockk(),
            ioDispatcher = dispatcher,
            network = mockk<NetworkMonitor> { every { state } returns connection },
            appState = mockk<AppStateRepository> { every { observeAppState() } returns profile },
        )

        try {
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { model.cards.collect {} }
            runCurrent()
            assertTrue(model.cards.value.isEmpty())
            coVerify(exactly = 0) { repository.refresh() }

            profile.value = AppState.Registered(7, "fixture", 1)
            connection.value = ConnectionState()
            runCurrent()
            assertEquals(deal, model.cards.value.single().deal)
            coVerify(exactly = 1) { repository.refresh() }

            connection.value = ConnectionState(internet = false)
            runCurrent()
            assertEquals(deal, model.cards.value.single().deal)
            coVerify(exactly = 1) { repository.refresh() }

            connection.value = ConnectionState()
            runCurrent()
            coVerify(exactly = 2) { repository.refresh() }

            model.refreshDeals()
            runCurrent()
            coVerify(exactly = 3) { repository.refresh() }

            model.showDealConfirmation(SmartContractButtonType.REJECT, deal)
            model.submitDealAction()
            model.submitDealAction()
            runCurrent()

            assertEquals(ContractModalState.Hidden, model.stateModal.value)
            coVerify(exactly = 1) { actions.reject(deal) }
            coVerify(exactly = 4) { repository.refresh() }
        } finally {
            model.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }
}
