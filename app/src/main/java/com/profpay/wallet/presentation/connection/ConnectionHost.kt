package com.profpay.wallet.presentation.connection

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.core.ui.R
import com.profpay.core.ui.components.connection.ConnectionIndicator
import com.profpay.core.ui.components.connection.ConnectionSignal
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.domain.user.model.ProfileRestoreState
import com.profpay.feature.settings.presentation.security.recovery.ProfileRestoreSheet
import com.profpay.feature.settings.presentation.security.recovery.ProfileStatusIcon
import com.profpay.wallet.presentation.ui.components.custom.LocalSuccessHost
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleHost
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsules
import com.profpay.wallet.presentation.ui.components.custom.showSuccess
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private sealed interface Details {
    data class Network(
        val reason: String?
    ) : Details

    data object Profile : Details
}

@Composable
internal fun ConnectionHost(
    state: ConnectionState,
    onRetry: () -> Unit,
    profileRestore: ProfileRestoreState? = null,
    openProfileFile: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val profile = profileRestore?.takeIf { state.profilePending && it != ProfileRestoreState.Restored }
    val issue = state.issue
    val latestRetry by rememberUpdatedState(onRetry)

    var details by remember(profileRestore != null) { mutableStateOf<Details?>(null) }
    val successes = remember { SuccessCapsules() }

    var previousIssue by remember { mutableStateOf(issue) }
    var message by remember { mutableStateOf("") }
    var showMessage by remember { mutableStateOf(false) }
    var retryCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(issue, retryCount) {
        val notice = when {
            details == Details.Profile -> null
            issue == null && previousIssue == ConnectionIssue.Profile && profileRestore == ProfileRestoreState.Restored ->
                "Профиль восстановлен"
            issue == null && previousIssue != null -> "Связь восстановлена"
            issue == previousIssue && retryCount > 0 && issue == ConnectionIssue.Internet -> "Интернет пока недоступен"
            issue == previousIssue && retryCount > 0 -> "Проверяем связь…"
            else -> null
        }

        previousIssue = issue
        if (issue == null && details is Details.Network) details = null

        showMessage = false
        if (notice == null) return@LaunchedEffect

        if (issue == null) {
            successes.state.showSuccess(notice)
        } else {
            message = notice
            showMessage = true
            delay(2200.milliseconds)
            showMessage = false
        }
    }

    val connection = remember(issue, profile, profileRestore != null) {
        ConnectionUi(
            issue = issue,
            showIssue = { reason -> details = if (profile != null) Details.Profile else Details.Network(reason) },
            retry = {
                retryCount++
                latestRetry()
            },
            profile = profile,
        )
    }

    val indicator = remember(connection) {
        connection.issue?.let {
            ConnectionIndicator(
                status = it.status,
                onRetry = connection.retry,
                openDetails = connection.details,
                openProfile = if (profile != null) connection.details else null,
                profileIcon = if (profile != null) {
                    { tint, modifier, description -> ProfileStatusIcon(profile, tint, modifier, description) }
                } else {
                    null
                },
            )
        }
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalConnection provides connection,
            LocalConnectionIndicator provides indicator,
            LocalSuccessHost provides successes,
            content = content,
        )

        SuccessCapsuleHost(successes, Modifier.align(Alignment.TopCenter))

        ConnectionRetryNotice(
            visible = showMessage && details == null,
            message = message,
            icon = issue?.status?.icon ?: R.drawable.pp_ui_offline,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 118.dp),
        )

        val network = details as? Details.Network
        BackHandler(enabled = network != null) { details = null }

        ConnectionSignal(
            status = issue?.status?.takeIf { network != null },
            reason = network?.reason,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 118.dp),
            onDismiss = { if (details == network) details = null },
            onRetry = connection.retry,
        )
    }

    if (details == Details.Profile && profileRestore != null) {
        ProfileRestoreSheet(
            state = profileRestore,
            onRetry = onRetry,
            onDismiss = { details = null },
            openProfileFile = openProfileFile,
        )
    }
}

@Composable
private fun ConnectionRetryNotice(
    visible: Boolean,
    message: String,
    @DrawableRes icon: Int,
    modifier: Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
    ) {
        Surface(shape = CircleShape, color = Color(0xFF18263A), shadowElevation = 6.dp) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(icon), null, Modifier.size(18.dp), Color(0xFFFFDA98))
                Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
