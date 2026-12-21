package com.profpay.wallet.presentation.ui.connection

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.network.monitor.ConnectionState
import com.profpay.wallet.R
import com.profpay.wallet.initializer.ProfileRestoreState
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.LocalSuccessHost
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleHost
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsules
import com.profpay.wallet.presentation.ui.components.custom.showSuccess
import com.profpay.wallet.presentation.ui.components.custom.signalTransition
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

internal class ConnectionUi(
    val issue: ConnectionIssue?,
    val showIssue: (String?) -> Unit,
    val retry: () -> Unit,
    val profile: ProfileRestoreState? = null,
) {
    val details: () -> Unit = { showIssue(null) }

    fun whenOnline(action: () -> Unit) {
        if (issue == null) action() else details()
    }
}

internal val LocalConnection = compositionLocalOf { ConnectionUi(null, {}, {}) }

internal val ConnectionIssue.title: String
    get() = when (this) {
        ConnectionIssue.Internet -> "Нет интернета"
        ConnectionIssue.Server -> "Сервер ProfPay недоступен"
        ConnectionIssue.Tron -> "Нет связи с нодой TRON"
        ConnectionIssue.Profile -> "Профиль не синхронизирован"
    }

internal val ConnectionIssue.message: String
    get() = when (this) {
        ConnectionIssue.Internet -> "Проверьте Wi-Fi или мобильный интернет."
        ConnectionIssue.Server -> "Интернет есть, но сервер ProfPay не отвечает."
        ConnectionIssue.Tron -> "Пока нет ответа от TRON, баланс может быть устаревшим."
        ConnectionIssue.Profile -> "Для сетевых операций нужно восстановить связь с профилем."
    }

internal val ConnectionIssue.icon: Int
    get() = if (this == ConnectionIssue.Internet) R.drawable.pp_offline else R.drawable.pp_cloud_offline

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
    val issue = if (profile != null && state.internet) ConnectionIssue.Profile else state.issue

    var details by remember(profileRestore != null) { mutableStateOf<Details?>(null) }
    val successes = remember { SuccessCapsules() }

    var previous by remember { mutableStateOf(issue) }
    var message by remember { mutableStateOf("") }
    var showMessage by remember { mutableStateOf(false) }
    var checks by remember { mutableIntStateOf(0) }

    LaunchedEffect(issue, checks) {
        val notice = when {
            details == Details.Profile -> null
            issue == null && previous == ConnectionIssue.Profile && profileRestore == ProfileRestoreState.Restored ->
                "Профиль восстановлен"
            issue == null && previous != null -> "Связь восстановлена"
            issue == previous && checks > 0 && issue == ConnectionIssue.Internet -> "Интернет пока недоступен"
            issue == previous && checks > 0 -> "Проверяем связь…"
            else -> null
        }
        previous = issue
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

    val connection = remember(issue, onRetry, profile, profileRestore != null) {
        ConnectionUi(
            issue = issue,
            showIssue = { reason -> details = if (profile != null) Details.Profile else Details.Network(reason) },
            retry = {
                checks++
                onRetry()
            },
            profile = profile,
        )
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalConnection provides connection,
            LocalSuccessHost provides successes,
            content = content,
        )

        SuccessCapsuleHost(successes, Modifier.align(Alignment.TopCenter))

        AnimatedVisibility(
            visible = showMessage && details == null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 118.dp),
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            Surface(shape = CircleShape, color = Color(0xFF18263A), shadowElevation = 6.dp) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(issue?.icon ?: R.drawable.pp_offline), null, Modifier.size(18.dp),
                        Color(0xFFFFDA98),
                    )
                    Text(message, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        val network = details as? Details.Network
        BackHandler(enabled = network != null) { details = null }

        ConnectionSignal(
            issue = issue?.takeIf { network != null },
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
internal fun ConnectionSignal(
    issue: ConnectionIssue?,
    reason: String?,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = issue?.let { it to reason },
        modifier = modifier.widthIn(max = 500.dp),
        contentAlignment = Alignment.BottomCenter,
        transitionSpec = { signalTransition() },
        label = "Проверка связи",
    ) { alert ->
        val (problem, context) = alert ?: return@AnimatedContent
        var checking by remember { mutableStateOf(false) }
        val explanation = context ?: (
            problem.message +
                " Балансы и история обновятся после подключения. Сохранённые адреса и сид-фраза доступны без сети."
        )

        ErrorSignal(
            title = problem.title,
            message = explanation,
            icon = problem.icon,
            onDismiss = onDismiss,
            action = SignalAction("Проверить связь", onClick = {
                if (!checking && issue == problem) {
                    checking = true
                    onDismiss()
                    onRetry()
                }
            }, retry = true),
        )
    }
}
