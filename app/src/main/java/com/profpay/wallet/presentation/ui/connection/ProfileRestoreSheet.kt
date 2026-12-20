package com.profpay.wallet.presentation.ui.connection

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.swipeGradient
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.ProfileRestoreState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileRestoreSheet(
    state: ProfileRestoreState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    openProfileFile: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val availableHeight = windowHeight - topInset

    val close: () -> Unit = {
        scope.launch {
            sheet.hide()
            if (!sheet.isVisible) onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        modifier = Modifier.heightIn(max = availableHeight),
        windowInsets = WindowInsets(0, 0, 0, 0),
        dragHandle = null,
        containerColor = colors.surface,
        scrimColor = if (colors.isGraphite) Color(0x8F02080E) else Color(0x7005112B),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 15.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(36.dp, 4.dp).background(colors.onSurfaceVariant.copy(alpha = .4f), CircleShape))

            Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                ProfileEmblem(state, Modifier.align(Alignment.TopCenter))
                IconButton(onClick = close, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(painterResource(R.drawable.pp_close), "Закрыть", Modifier.size(22.dp), colors.onSurfaceVariant)
                }
            }

            AnimatedContent(
                targetState = state,
                modifier = Modifier.padding(top = 12.dp),
                transitionSpec = {
                    (fadeIn(tween(190, delayMillis = 80)) + slideInVertically(tween(240)) { it / 24 })
                        .togetherWith(fadeOut(tween(110)))
                },
                label = "Восстановление профиля",
            ) { phase ->
                ProfileRestoreContent(phase, onRetry, close, openProfileFile)
            }
        }
    }
}

@Composable
private fun ProfileRestoreContent(
    state: ProfileRestoreState,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    openProfileFile: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val styles = MaterialTheme.typography
    var checkedOffline by remember { mutableStateOf(false) }

    if (checkedOffline) {
        LaunchedEffect(Unit) {
            delay(2200.milliseconds)
            checkedOffline = false
        }
    }

    val title = when (state) {
        ProfileRestoreState.Restoring -> "Восстанавливаем профиль"
        ProfileRestoreState.Offline -> "Нет интернета"
        ProfileRestoreState.Failed -> "Не удалось восстановить профиль"
        ProfileRestoreState.Restored -> "Профиль восстановлен"
        ProfileRestoreState.DeviceApproval -> "Подтвердите это устройство"
        ProfileRestoreState.DeviceDenied -> "Вход отклонён"
        ProfileRestoreState.InvalidFile -> "Не удалось открыть доступ"
    }
    val message = when (state) {
        ProfileRestoreState.Restoring -> "Подтверждаем ваши адреса. Можно закрыть окно и продолжить работу с кошельком."
        ProfileRestoreState.Offline -> if (checkedOffline) {
            "Интернет пока недоступен. Проверьте Wi-Fi или мобильную сеть."
        } else {
            "Кошелёк доступен офлайн. Восстановление профиля продолжится, когда появится интернет."
        }
        ProfileRestoreState.Failed -> "Кошельки по-прежнему доступны. Попробуйте ещё раз чуть позже."
        ProfileRestoreState.Restored -> "Адреса подтверждены. Балансы и история обновятся в кошельке."
        ProfileRestoreState.DeviceApproval -> "Разрешите вход в «Активных устройствах» на доверенном телефоне или откройте резервный файл."
        ProfileRestoreState.DeviceDenied -> "Доверенный телефон отклонил запрос. Новый запрос можно отправить после истечения текущего."
        ProfileRestoreState.InvalidFile -> "Проверьте пароль, резервный файл и подключение к ProfPay."
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            modifier = Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
            style = styles.headlineSmall.copy(fontSize = 23.sp, lineHeight = 27.sp, lineBreak = LineBreak.Heading),
            textAlign = TextAlign.Center,
            color = colors.onSurface,
        )
        Text(
            text = message,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 20.dp)
                .animateContentSize(tween(190)),
            style = styles.bodyMedium.copy(fontSize = 16.sp, lineHeight = 23.sp, lineBreak = LineBreak.Heading),
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth().background(colors.background, RoundedCornerShape(15.dp))
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.pp_settings_verified), null, Modifier.size(20.dp), colors.primary)
            Text("Сид-фраза не нужна", style = styles.bodySmall, fontSize = 15.sp, color = colors.onSurface)
        }

        val retry = state != ProfileRestoreState.Restoring && state != ProfileRestoreState.Restored
        val label = when (state) {
            ProfileRestoreState.Restoring -> "К кошельку"
            ProfileRestoreState.Offline -> "Проверить связь"
            ProfileRestoreState.Failed -> "Повторить"
            ProfileRestoreState.Restored -> "Открыть кошелёк"
            ProfileRestoreState.DeviceApproval, ProfileRestoreState.DeviceDenied, ProfileRestoreState.InvalidFile -> "Проверить подтверждение"
        }
        val shape = RoundedCornerShape(18.dp)

        Button(
            onClick = {
                if (retry) {
                    checkedOffline = state == ProfileRestoreState.Offline
                    onRetry()
                } else {
                    onClose()
                }
            },
            modifier = Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 56.dp)
                .background(swipeGradient(), shape),
            shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        ) {
            if (retry) Icon(painterResource(R.drawable.pp_sync), null, Modifier.size(20.dp))
            Text(label, Modifier.padding(horizontal = 8.dp), style = styles.bodyLarge, textAlign = TextAlign.Center)
            if (!retry) Icon(painterResource(R.drawable.pp_forward), null, Modifier.size(20.dp))
        }

        if (openProfileFile != null && (state == ProfileRestoreState.DeviceApproval || state == ProfileRestoreState.InvalidFile)) {
            TextButton(onClick = openProfileFile, modifier = Modifier.fillMaxWidth()) {
                Text("Открыть резервный файл", style = styles.bodyLarge)
            }
        }

        if (retry) {
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text("К кошельку", style = styles.bodyLarge)
            }
        }
    }
}
