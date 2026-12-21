package com.profpay.wallet.presentation.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.domain.user.model.DeviceStatus
import com.profpay.domain.user.model.PendingProfileDevice
import com.profpay.wallet.R
import com.profpay.wallet.notification.NotificationUtils
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAction
import com.profpay.wallet.presentation.ui.feature.settings.DeviceSheetIcon
import com.profpay.wallet.presentation.ui.feature.settings.ProfileRecoveryFileDialog
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.viewmodel.settings.DeviceFeedback
import com.profpay.wallet.presentation.viewmodel.settings.WalletDevicesViewModel
import com.profpay.wallet.security.WalletDeviceAccess.Document
import com.profpay.wallet.security.WalletDeviceAccess.Session
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val deviceTime = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.forLanguageTag("ru"))

internal fun Long.localTime(): String = deviceTime.format(Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()))

private val timeOnly = DateTimeFormatter.ofPattern("HH:mm")
private val shortTime = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))

internal fun Long.loginTimeLabel(): String {
    val instant = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

    return if (instant.toLocalDate() == LocalDate.now(instant.zone)) instant.format(timeOnly) else deviceTimeLabel()
}

internal fun Long.deviceTimeLabel(): String {
    val instant = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
    val today = LocalDate.now(instant.zone)

    return when (instant.toLocalDate()) {
        today -> "Сегодня, ${instant.format(timeOnly)}"
        today.minusDays(1) -> "Вчера, ${instant.format(timeOnly)}"
        else -> if (instant.year == today.year) instant.format(shortTime) else localTime()
    }
}

internal fun String.shortWallet() = take(6) + "…" + takeLast(5)

@Composable
internal fun LoginWarning(viewModel: WalletDevicesViewModel, viewingDevices: Boolean, openDevices: () -> Unit) {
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

@Composable
internal fun LoginWarningContent(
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

@Composable
internal fun SettingsDevicesScreen(
    viewModel: WalletDevicesViewModel,
    onBack: () -> Unit,
    openReserve: () -> Unit,
    afterMerge: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val session = state.session
    var securityEnabled by remember { mutableStateOf(true) }
    var pendingDocument by remember { mutableStateOf<Document?>(null) }
    var pickedFile by remember { mutableStateOf<Pair<Document, Uri>?>(null) }
    var passwordSession by remember { mutableStateOf<Session?>(null) }
    var fileError by remember { mutableStateOf<String?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        viewModel.documentReturned()
        passwordSession = null
        pickedFile = pendingDocument?.let { document -> uri?.let { document to it } }
        pendingDocument = null
    }

    LaunchedEffect(pickedFile) {
        passwordSession = pickedFile?.first?.let { viewModel.awaitDocumentSession(it) }
    }

    fun createFile() {
        if (pendingDocument != null) return
        pendingDocument = viewModel.documentLaunched(session) ?: return
        try {
            save.launch("ProfPay-profile.ppprofile")
        } catch (_: ActivityNotFoundException) {
            pendingDocument = null
            viewModel.documentCancelled()
            fileError = "Не удалось открыть приложение для выбора файла."
        } catch (_: SecurityException) {
            pendingDocument = null
            viewModel.documentCancelled()
            fileError = "Android не разрешил открыть выбор файла."
        }
    }

    val file = pickedFile
    if (file != null && session != null && passwordSession == session && state.status?.wallet == file.first.wallet) {
        key(session, file) {
            ProfileRecoveryFileDialog(
                replacing = state.status?.protection?.hasRecoveryFile == true,
                dismiss = { pickedFile = null },
            ) { password ->
                if (pickedFile === file) {
                    pickedFile = null
                    viewModel.saveRecoveryFile(session, file.first, context.contentResolver, file.second, password)
                } else {
                    password.fill('\u0000')
                }
            }
        }
    }

    val feedback = state.feedback
    val error = fileError
    when {
        error != null -> AccessResult("Защита профиля", error, failed = true) { fileError = null }
        feedback != null -> DecisionResult(feedback) { viewModel.dismissFeedback(session) }
    }

    LifecycleResumeEffect(viewModel) {
        securityEnabled = NotificationUtils.securityEnabled(context)
        viewModel.refresh()
        onPauseOrDispose { }
    }

    DevicesContent(
        state = state,
        securityEnabled = securityEnabled,
        onBack = onBack,
        refresh = { viewModel.refresh(it, session) },
        openReserve = openReserve,
        saveRecoveryFile = { createFile() },
        afterMerge = afterMerge,
        decideDevice = { request, approve -> viewModel.decideDevice(session, request, approve) },
        openSettings = {
            val intent = NotificationUtils.securitySettings(context)
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        },
    )
}

@Composable
private fun DecisionResult(feedback: DeviceFeedback, onDismiss: () -> Unit) {
    when (feedback) {
        DeviceFeedback.LoginAllowed -> AccessResult(
            "Вход разрешён",
            "Можно продолжить вход на новом устройстве.",
            onDismiss = onDismiss,
        )

        DeviceFeedback.LoginDenied -> AccessResult(
            "Запрос отклонён",
            "Вход с нового устройства не разрешён.",
            onDismiss = onDismiss,
        )

        DeviceFeedback.MergeAllowed -> AccessResult(
            "Объединение разрешено",
            "Продолжите импорт на устройстве, с которого отправлен запрос.",
            onDismiss = onDismiss,
        )

        DeviceFeedback.MergeDenied -> AccessResult(
            "Импорт отменён",
            "Профили остались без изменений.",
            onDismiss = onDismiss,
        )

        DeviceFeedback.LoginRecognized -> AccessResult(
            "Вход отмечен как свой",
            "Устройство осталось в списке подключений.",
            onDismiss = onDismiss,
        )

        DeviceFeedback.DecisionUnconfirmed -> AccessResult(
            "Не удалось подтвердить решение",
            "Если запрос исчез из списка, проверьте результат на устройстве, с которого его отправили.",
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoverySaved -> AccessResult(
            "Файл сохранён",
            "Вход с нового устройства теперь требует подтверждения.",
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryUnconfirmed -> AccessResult(
            "Регистрация файла не подтверждена",
            "Сохраните этот файл и предыдущий, если он есть. Проверьте доступ на доверенном устройстве.",
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryWriteFailed -> AccessResult(
            "Не удалось сохранить файл",
            "Проверьте доступ к выбранной папке и попробуйте ещё раз.",
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryFirstDeviceRequired -> AccessResult(
            "Защита профиля",
            "Включите защиту на первом телефоне, привязанном к профилю.",
            failed = true,
            onDismiss = onDismiss,
        )

        DeviceFeedback.RecoveryTrustedDeviceRequired -> AccessResult(
            "Защита профиля",
            "Закройте и снова откройте приложение на доверенном телефоне.",
            failed = true,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun AccessResult(title: String, message: String, failed: Boolean = false, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    DeviceAccessSheet(
        title = title,
        onDismiss = onDismiss,
        illustration = {
            if (failed) {
                DeviceSheetIcon(R.drawable.pp_security_emergency, colors.error)
            } else {
                DeviceSheetIcon(R.drawable.pp_check, colors.greenColor)
            }
        },
    ) {
        SheetText(message)
        DeviceAction(if (failed) "Понятно" else "Готово", onClick = onDismiss)
    }
}
