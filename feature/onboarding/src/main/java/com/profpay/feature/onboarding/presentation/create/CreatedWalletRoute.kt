package com.profpay.feature.onboarding.presentation.create

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.profpay.feature.onboarding.presentation.model.WalletAddedViewModel
import com.profpay.feature.onboarding.presentation.model.WalletCreationState
import com.profpay.feature.onboarding.presentation.seed.CreateNewWalletState
import com.profpay.feature.onboarding.presentation.seed.CreateNewWalletViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

@Composable
fun CreatedWalletRoute(
    goToHome: () -> Unit,
    viewModel: CreateNewWalletViewModel,
    onExpired: () -> Unit,
    whenOnline: (() -> Unit) -> Unit,
    added: WalletAddedViewModel = hiltViewModel(),
) {
    val wallet by viewModel.state.collectAsStateWithLifecycle()
    val creation by added.creation.collectAsStateWithLifecycle()

    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val openHome by rememberUpdatedState(goToHome)
    val saved = creation as? WalletCreationState.Saved

    BackHandler(enabled = creation == WalletCreationState.Saving || saved != null) {
        // Не прерываем запись и не возвращаемся к подтверждению уже созданного кошелька.
    }

    LaunchedEffect(saved, lifecycle) {
        if (saved != null) {
            delay((if (saved.needsSelection) 2600L else 900L).milliseconds)
            lifecycle.withResumed { openHome() }
        }
    }

    when (val current = wallet) {
        CreateNewWalletState.Loading,
        CreateNewWalletState.Expired,
        CreateNewWalletState.Failed -> {
            LaunchedEffect(Unit) { onExpired() }
            WalletCreationPending()
        }

        is CreateNewWalletState.Success -> WalletCreationScreen(
            state = creation,
            onCreate = { whenOnline { added.onWalletCreatedClicked(current.walletData) } },
        )
    }
}
