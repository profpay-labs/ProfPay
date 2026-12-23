package com.profpay.feature.settings.presentation.main

import com.profpay.domain.config.repository.AutoAmlSettingsRepository
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.model.TelegramDataResult
import com.profpay.domain.user.model.local.UserSettings
import com.profpay.domain.user.repository.AppStateRepository
import com.profpay.domain.user.repository.UserRepository
import com.profpay.domain.user.repository.local.ProfileLocalRepository
import com.profpay.domain.user.repository.local.SettingsLocalRepository
import com.profpay.feature.settings.presentation.account.SettingsAccountViewModel
import com.profpay.feature.settings.presentation.model.ProfileState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val profiles = mockk<ProfileLocalRepository>()
    private val appState = mockk<AppStateRepository>()
    private val identity = MutableStateFlow<AppState>(AppState.Registered(1, "test-app", 1))
    private val users = mockk<UserRepository>()
    private val settings = mockk<SettingsLocalRepository>()
    private val aml = mockk<AutoAmlSettingsRepository> { every { enabled } returns MutableStateFlow(true) }
    private val id = MutableStateFlow<Long?>(null)
    private val username = MutableStateFlow<String?>(null)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { profiles.getAppId() } returns "test-app"
        coEvery { profiles.getUserId() } returns 1L
        every { appState.observeAppState() } returns identity
        every { profiles.observeTelegramId() } returns id
        every { profiles.observeTelegramUsername() } returns username
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun profileTracksRoomAndHidesStaleUsernameAfterUnlink() = runTest(dispatcher) {
        val model = SettingsAccountViewModel(profiles, users, appState, dispatcher)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()

        fun current() = (model.state.value as ProfileState.Ready).profile

        assertFalse(current().linked)
        id.value = 42
        username.value = " @user "
        runCurrent()
        assertEquals("@user", current().handle)

        id.value = 0
        runCurrent()
        assertEquals(null, current().handle)
    }

    @Test
    fun incompleteProfileCannotGenerateTelegramLink() = runTest(dispatcher) {
        identity.value = AppState.NeedsProfileRestore
        val model = SettingsAccountViewModel(profiles, users, appState, dispatcher)
        backgroundScope.launch { model.state.collect {} }
        runCurrent()
        assertEquals(ProfileState.Unavailable, model.state.value)

        identity.value = AppState.Registered(1, "test-app", 1)
        runCurrent()
        assertTrue(model.state.value is ProfileState.Ready)
    }

    @Test
    fun concurrentRefreshUsesOneRequestAndUpdatesLocalProfile() = runTest(dispatcher) {
        coEvery { users.getTelegramData("test-app") } returns Result.success(TelegramDataResult(42, "user"))
        coEvery { profiles.updateTelegram(42, "user") } returns Unit
        val model = SettingsAccountViewModel(profiles, users, appState, dispatcher)

        model.refreshTelegram()
        model.refreshTelegram()
        advanceUntilIdle()

        coVerify(exactly = 1) { users.getTelegramData("test-app") }
        coVerify(exactly = 1) { profiles.updateTelegram(42, "user") }
    }

    @Test
    fun savesTelegramChoiceOnlyAfterExplicitAction() = runTest(dispatcher) {
        coEvery { settings.get() } returns null
        coEvery { settings.createDefaultIfNotExists() } returns Unit
        coEvery { settings.updateBotActive(true) } returns Unit
        val model = SettingsViewModel(settings, aml)
        advanceUntilIdle()

        assertFalse(model.telegramEnabled.value)
        coVerify(exactly = 0) { settings.updateBotActive(any()) }

        model.setTelegramEnabled(true)
        advanceUntilIdle()

        assertTrue(model.telegramEnabled.value)
        coVerify(exactly = 1) { settings.updateBotActive(true) }
    }

    @Test
    fun failedSaveKeepsLastKnownTelegramChoice() = runTest(dispatcher) {
        coEvery { settings.get() } returns UserSettings(1, "ru", true, null, false)
        coEvery { settings.createDefaultIfNotExists() } returns Unit
        coEvery { settings.updateBotActive(false) } throws IOException()
        val model = SettingsViewModel(settings, aml)

        model.setTelegramEnabled(false)
        advanceUntilIdle()

        assertTrue(model.telegramEnabled.value)
        assertTrue(model.events.first() is SettingsEvent.ShowError)
    }
}
