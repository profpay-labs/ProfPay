package com.profpay.feature.settings.presentation.security.devices.notices

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.feature.settings.presentation.security.devices.WalletDevicesViewModel

@Composable
fun LoginWarning(
    viewModel: WalletDevicesViewModel,
    viewingDevices: Boolean,
    openDevices: () -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(lifecycle, viewModel) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.observe() }
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val locked by viewModel.locked.collectAsStateWithLifecycle()

    if (locked) return

    val session = state.session ?: return
    val status = state.status ?: return
    val feedback = state.feedback

    if (feedback != null && !viewingDevices) {
        DecisionResult(feedback) { viewModel.dismissFeedback(session) }
    }

    key(session) {
        LoginWarningContent(
            status = status,
            busy = state.busy,
            openDevices = openDevices,
            decideDevice = { request, approve -> viewModel.decideDevice(session, request, approve) },
            acknowledge = { viewModel.refresh(it, session) },
            suppressed = viewingDevices || feedback != null,
        )
    }
}
