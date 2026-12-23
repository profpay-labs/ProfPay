package com.profpay.feature.settings.presentation.security.devices.notices

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.feature.settings.presentation.security.devices.components.key
import com.profpay.feature.settings.presentation.security.devices.requests.DeviceRequestDialog

@Composable
fun LoginWarningContent(
    status: DeviceStatus,
    busy: Boolean,
    openDevices: () -> Unit,
    decideDevice: (PendingProfileDevice, Boolean) -> Unit,
    acknowledge: (String) -> Unit,
    suppressed: Boolean = false,
) {
    // Скрытые события остаются в «Активных устройствах». Крестик не отправляет решение на сервер.
    var dismissed by remember(status.wallet) { mutableStateOf(emptySet<String>()) }
    if (suppressed) return

    val pending = status.pendingDevices.firstOrNull { it.key !in dismissed }

    if (pending != null) {
        key(status.wallet, pending, status.protection.hasRecoveryFile) {
            DeviceRequestDialog(
                request = pending,
                protection = status.protection,
                busy = busy,
                onDismiss = { dismissed = dismissed + pending.key },
                openDevices = openDevices,
                decide = { approve -> decideDevice(pending, approve) },
            )
        }
        return
    }

    val alert = status.alerts.firstOrNull { it.key !in dismissed } ?: return
    key(status.wallet, alert.id) {
        LoginAlertCapsule(
            alert = alert,
            busy = busy,
            onDismiss = { dismissed = dismissed + alert.key },
            openDevices = openDevices,
            acknowledge = { acknowledge(alert.id) },
        )
    }
}
