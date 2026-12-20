package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.domain.user.repository.RestoreAdmission
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAccessSheet
import com.profpay.wallet.presentation.ui.feature.settings.DeviceAction
import com.profpay.wallet.presentation.ui.feature.settings.DeviceNote
import com.profpay.wallet.presentation.ui.feature.settings.DeviceSheetIcon
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletRefreshIndicator
import com.profpay.wallet.presentation.ui.shared.utils.formatAddress
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.viewmodel.createorrecovery.WalletCreationState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecoveryLoginSheet(
    address: String?,
    failure: WalletCreationState.Failed,
    checking: Boolean,
    onCheck: () -> Unit,
    onOpenFile: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    if (!failure.retryable || failure.profileAdmission == RestoreAdmission.Denied) {
        DeviceAccessSheet(
            title = failure.title,
            onDismiss = onCancel,
            illustration = { DeviceSheetIcon(R.drawable.pp_security_emergency, colors.error) },
        ) {
            Text(failure.message, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            DeviceAction("Вернуться к вводу", onClick = onCancel)
        }
        return
    }

    val busy by rememberUpdatedState(checking)
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !busy },
    )
    val compact = LocalConfiguration.current.screenWidthDp < 350
    val hasFileOption = failure.canOpenRecoveryFile
    val fileError = failure.filePickerFailed || failure.profileAdmission == RestoreAdmission.InvalidRecoveryFile
    var useFile by rememberSaveable(address, hasFileOption, fileError) { mutableStateOf(hasFileOption && fileError) }

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheet,
        containerColor = colors.surface,
        scrimColor = if (colors.isGraphite) Color(0xA6040810) else Color(0x80081731),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        windowInsets = WindowInsets(0, 0, 0, 0),
        dragHandle = null,
        tonalElevation = 0.dp,
    ) {
        val enabled = !checking && sheet.currentValue == SheetValue.Expanded && sheet.targetValue == SheetValue.Expanded
        val spacing = if (compact) 14.dp else 19.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = spacing, end = spacing, top = 11.dp, bottom = 9.dp),
        ) {
            Spacer(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(36.dp, 4.dp)
                    .background(colors.outlineVariant, CircleShape),
            )
            LoginHeader(address, hasFileOption, compact, enabled, onCancel)

            if (hasFileOption) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing)
                        .height(IntrinsicSize.Min)
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LoginOption(
                        label = "Телефон",
                        artwork = R.drawable.pp_login_phone,
                        selected = !useFile,
                        enabled = enabled,
                        onSelect = { useFile = false },
                        modifier = Modifier.weight(1f),
                    )
                    LoginOption(
                        label = "Резервный файл",
                        artwork = R.drawable.pp_login_file,
                        selected = useFile,
                        enabled = enabled,
                        onSelect = { useFile = true },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Spacer(Modifier.height(spacing))
            }

            AnimatedContent(
                targetState = useFile,
                transitionSpec = {
                    val enter = slideInHorizontally(tween(220)) { width ->
                        if (targetState) width / 14 else -width / 14
                    }

                    (enter + fadeIn(tween(180, 50))) togetherWith fadeOut(tween(100))
                },
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                label = "LoginInstructions",
            ) { file ->
                Column(Modifier.fillMaxWidth().heightIn(min = 200.dp).padding(bottom = 16.dp)) {
                    if (file) {
                        FileInstructions(if (fileError) failure else null)
                    } else {
                        val hint = if (fileError) "Разрешите вход в ProfPay и вернитесь на этот телефон." else failure.message
                        PhoneInstructions(hint)
                    }
                }
            }

            LoginAction(useFile, checking, enabled, onClick = if (useFile) onOpenFile else onCheck)

            TextButton(onClick = onCancel, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text("Отменить восстановление", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LoginHeader(
    address: String?,
    hasFileOption: Boolean,
    compact: Boolean,
    enabled: Boolean,
    onCancel: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Box(Modifier.fillMaxWidth()) {
        Text(
            text = if (hasFileOption) "Как подтвердить вход?" else "Подтвердите вход",
            modifier = Modifier.padding(top = 18.dp, end = 46.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            fontSize = if (compact) 20.sp else 22.sp,
            lineHeight = 26.sp,
            color = colors.onSurface,
        )

        IconButton(onClick = onCancel, enabled = enabled, modifier = Modifier.align(Alignment.TopEnd)) {
            Icon(
                painterResource(R.drawable.pp_close),
                contentDescription = "Закрыть и отменить восстановление",
                modifier = Modifier.size(30.dp).background(colors.surfaceVariant, CircleShape).padding(7.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }

    Text(
        text = buildAnnotatedString {
            append(if (hasFileOption) "Выберите способ входа в кошелёк" else "Для входа в кошелёк")
            if (address != null) {
                withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) {
                    append(" " + formatAddress(address, 6))
                }
            }

            append(if (hasFileOption) " на этом устройстве." else " нужен доступ к доверенному телефону.")
        },
        modifier = Modifier.padding(top = 6.dp),
        style = MaterialTheme.typography.bodyMedium,
        fontSize = if (compact) 13.sp else 14.sp,
        lineHeight = 20.sp,
        color = colors.onSurfaceVariant,
    )
}

@Composable
private fun LoginOption(
    label: String,
    @DrawableRes artwork: Int,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val compact = LocalConfiguration.current.screenWidthDp < 350

    val background by animateColorAsState(
        if (selected) colors.primaryContainer else colors.surfaceVariant,
        animationSpec = tween(190),
        label = "LoginOptionBackground",
    )
    val scale by animateFloatAsState(if (selected) 1f else .94f, tween(220), label = "LoginOptionScale")

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(background)
            .border(1.dp, if (selected) colors.primary else Color.Transparent, shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Image(
                painterResource(artwork),
                contentDescription = null,
                modifier = Modifier
                    .size(if (compact) 65.dp else 74.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
            )

            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontSize = if (compact) 12.5.sp else 13.5.sp,
                lineHeight = 17.sp,
                color = if (selected) colors.primary else colors.onSurface,
                textAlign = TextAlign.Center,
            )
        }

        val mark = Modifier.align(Alignment.TopEnd).padding(10.dp).size(17.dp)
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                modifier = mark.background(colors.primary, CircleShape).padding(2.dp),
                tint = colors.onPrimary,
            )
        } else {
            Spacer(mark.border(1.dp, colors.outline.copy(alpha = .55f), CircleShape))
        }
    }
}

@Composable
private fun PhoneInstructions(hint: String) {
    val colors = MaterialTheme.colorScheme

    Text("На доверенном телефоне", style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)

    Column(Modifier.padding(vertical = 13.dp)) {
        LoginStep("Настройки", R.drawable.pp_nav_settings)
        LoginStep("Безопасность", R.drawable.pp_settings_verified)
        LoginStep("Активные устройства", R.drawable.pp_settings_phone, last = true)
    }

    Text(hint, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, lineHeight = 19.sp)
}

@Composable
private fun LoginStep(label: String, @DrawableRes icon: Int, last: Boolean = false) {
    val colors = MaterialTheme.colorScheme

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier
                .size(26.dp)
                .background(if (last) colors.primaryContainer else colors.surfaceVariant, RoundedCornerShape(9.dp))
                .padding(5.dp),
            tint = if (last) colors.primary else colors.onSurfaceVariant,
        )
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = colors.onSurface)
    }

    if (!last) {
        Spacer(Modifier.padding(start = 12.dp).size(2.dp, 11.dp).background(colors.outlineVariant))
    }
}

@Composable
private fun FileInstructions(error: WalletCreationState.Failed?) {
    val colors = MaterialTheme.colorScheme

    Text(
        text = error?.title ?: "Если нет доступа к телефону",
        style = MaterialTheme.typography.bodyLarge,
        color = if (error == null) colors.onSurface else colors.error,
    )
    Text(
        text = error?.message ?: "Выберите файл .ppprofile, который вы сохранили заранее, и введите пароль от него.",
        modifier = Modifier.padding(top = 8.dp, bottom = 13.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
        lineHeight = 19.sp,
    )

    DeviceNote("Файл действует один раз. После восстановления создайте новый.", warning = true)
}

@Composable
private fun LoginAction(file: Boolean, checking: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        shape = RoundedCornerShape(16.dp),
    ) {
        if (checking) {
            WalletRefreshIndicator(true, 0f, Modifier.size(20.dp))
        } else {
            val icon = if (file) R.drawable.pp_device_recovery_file else R.drawable.pp_refresh
            Icon(painterResource(icon), null, Modifier.size(18.dp))
        }

        val label = when {
            checking -> "Проверяем…"
            file -> "Выбрать файл"
            else -> "Проверить вход"
        }
        Text(
            text = label,
            modifier = Modifier.padding(start = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}
