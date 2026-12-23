package com.profpay.wallet.presentation.connection

import androidx.compose.runtime.compositionLocalOf
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.ui.R
import com.profpay.core.ui.components.connection.ConnectionStatus
import com.profpay.domain.user.model.ProfileRestoreState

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

private val internetStatus = ConnectionStatus(
    label = "Офлайн",
    title = "Нет интернета",
    message = "Проверьте Wi-Fi или мобильный интернет.",
    icon = R.drawable.pp_ui_offline,
)

private val profileStatus = ConnectionStatus(
    label = "Профиль",
    title = "Профиль не синхронизирован",
    message = "Для сетевых операций нужно восстановить связь с профилем.",
    icon = R.drawable.pp_ui_cloud_offline,
)

internal val ConnectionIssue.status: ConnectionStatus
    get() = when (this) {
        ConnectionIssue.Internet -> internetStatus
        ConnectionIssue.Profile -> profileStatus
    }

internal val ConnectionIssue.title: String get() = status.title
