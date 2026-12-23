package com.profpay.feature.onboarding.presentation.welcome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.profpay.core.ui.R
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import kotlinx.coroutines.launch

@Composable
fun WelcomeRoute(
    viewModel: WelcomingViewModel = hiltViewModel(),
    goToCreateOrRecovery: () -> Unit,
) {
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    WelcomeScreen(saving = saving) {
        if (saving) return@WelcomeScreen
        saving = true

        scope.launch {
            if (viewModel.acceptAgreement()) {
                goToCreateOrRecovery()
            } else {
                saving = false
                failed = true
            }
        }
    }

    if (failed) {
        PrismError(
            title = "Согласие не сохранено",
            message = "Вернитесь к соглашению и попробуйте ещё раз.",
            actionLabel = "К соглашению",
            actionIcon = R.drawable.pp_ui_forward,
            onAction = { failed = false },
            onDismiss = { failed = false },
        )
    }
}
