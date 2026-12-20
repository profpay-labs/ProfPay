package com.profpay.wallet.presentation.ui.screens.settings

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.feature.settings.SecurityBackupsCard
import com.profpay.wallet.presentation.ui.feature.settings.SecurityDevicesCard
import com.profpay.wallet.presentation.ui.feature.settings.SettingsBackBar
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import com.profpay.wallet.security.EmergencyPrivacy

@Composable
fun SettingsSecurityScreen(
    goToBack: () -> Unit,
    goToLock: () -> Unit,
    goToEmergency: (() -> Unit)? = null,
    goToDevices: (() -> Unit)? = null,
    goToBackups: (() -> Unit)? = null,
) {
    val preferences = sharedPref()
    val showBiometry = !EmergencyPrivacy.active(LocalContext.current) &&
        !preferences.booleanSetting(BIOMETRY_HIDDEN, false)
    val biometry = if (showBiometry) preferences.booleanSetting(BIOMETRIC_LOGIN, true) else null
    val primary = WalletSpace.current == WalletSpace.Primary
    val emergency = goToEmergency.takeIf { primary }
    val backups = goToBackups.takeIf { primary }

    SecurityLayout(
        header = { SettingsBackBar("Безопасность", goToBack, MaterialTheme.colorScheme.onBackground) },
        sectionSpacing = if (compactScreenHeight) 14.dp else 20.dp,
    ) { compact, available ->
        if (goToDevices != null && backups != null && available >= 270.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 12.dp),
            ) {
                val card = Modifier.weight(1f)

                SecurityDevicesCard(modifier = card.securityButton(goToDevices))
                SecurityBackupsCard(modifier = card.securityButton(backups))
            }
        } else {
            // При крупном шрифте оставляем всю ширину для каждого действия.
            if (goToDevices != null) {
                SecurityDevicesCard(modifier = Modifier.fillMaxWidth().securityButton(goToDevices), inline = true)
            }

            if (backups != null) {
                SecurityBackupsCard(modifier = Modifier.fillMaxWidth().securityButton(backups), inline = true)
            }
        }

        SecuritySection("Вход в кошелёк") {
            LoginOptions(
                biometry = biometry,
                compact = compact,
                onBiometryChange = { enabled -> preferences.edit { putBoolean(BIOMETRIC_LOGIN, enabled) } },
                onPin = goToLock,
            )
        }

        if (emergency != null) {
            SecuritySection("На случай угрозы") {
                EmergencyAccessRow(compact, emergency)
            }
        }
    }
}

@Composable
internal fun SecurityLayout(
    header: @Composable () -> Unit,
    sectionSpacing: Dp = 23.dp,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.(compact: Boolean, available: Dp) -> Unit,
) {
    SecurityFrame(header) { compact, available, inset ->
        Column(
            modifier = Modifier.securityScroll(scrollState, inset),
            verticalArrangement = Arrangement.spacedBy(sectionSpacing),
        ) {
            content(compact, available)
        }
    }
}

@Composable
internal fun Modifier.securityScroll(scrollState: ScrollState, inset: Dp): Modifier =
    fillMaxWidth()
        .verticalScroll(scrollState)
        .walletNavigationPadding()
        .padding(start = inset, end = inset, top = 9.dp, bottom = 22.dp)

@Composable
internal fun SecurityFrame(
    header: @Composable () -> Unit,
    content: @Composable (compact: Boolean, available: Dp, inset: Dp) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val window = LocalActivity.current?.window
    val view = LocalView.current

    // Здесь шапка продолжает фон экрана. На соседних экранах у строки состояния тёмный фон.
    LifecycleResumeEffect(window, view, colors.isGraphite) {
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = !colors.isGraphite

        onPauseOrDispose { bars?.isAppearanceLightStatusBars = false }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        header()
        SuccessCapsuleSpace()

        BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            val compact = maxWidth < 355.dp
            val inset = if (compact) 13.dp else 17.dp
            val available = (maxWidth - inset * 2) / LocalDensity.current.fontScale

            content(compact, available, inset)
        }
    }
}

@Composable
private fun SecuritySection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.sectionTitle,
            color = MaterialTheme.colorScheme.onBackground,
        )

        content()
    }
}

@Composable
private fun LoginOptions(
    biometry: Boolean?,
    compact: Boolean,
    onBiometryChange: (Boolean) -> Unit,
    onPin: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth().securitySurface()) {
        if (biometry != null) {
            SecurityOptionRow(
                icon = R.drawable.pp_settings_finger,
                title = "Биометрия",
                description = "Вход без ввода PIN-кода",
                compact = compact,
                modifier = Modifier.toggleable(value = biometry, role = Role.Switch, onValueChange = onBiometryChange),
            ) {
                BiometrySwitch(biometry)
            }

            HorizontalDivider(
                modifier = Modifier.padding(start = if (compact) 56.dp else 64.dp, end = 15.dp),
                color = colors.outline.copy(alpha = 0.19f),
            )
        }

        SecurityOptionRow(
            icon = R.drawable.pp_settings_lock,
            title = "Сменить PIN-код",
            compact = compact,
            modifier = Modifier.clickable(role = Role.Button, onClick = onPin),
        )
    }
}

@Composable
private fun BiometrySwitch(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val inactive = if (colors.isGraphite) Color(0xFF59636D) else Color(0xFFB5BFD0)
    val progress = animateFloatAsState(if (checked) 1f else 0f, tween(230), label = "Биометрия")

    Spacer(
        Modifier.size(40.dp, 24.dp).drawBehind {
            val value = progress.value
            val position = if (layoutDirection == LayoutDirection.Ltr) value else 1f - value
            val radius = size.height / 2

            drawRoundRect(lerp(inactive, colors.primary, value), cornerRadius = CornerRadius(radius))
            drawCircle(
                color = lerp(Color.White, colors.onPrimary, value),
                radius = radius - 3.dp.toPx(),
                center = Offset(radius + (size.width - size.height) * position, radius),
            )
        },
    )
}

@Composable
private fun EmergencyAccessRow(compact: Boolean, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.isGraphite

    SecurityOptionRow(
        icon = R.drawable.pp_security_emergency,
        title = "Экстренный доступ",
        description = "Скрытый кошелёк и код удаления",
        compact = compact,
        modifier = Modifier.securityButton(onClick),
        iconColor = if (dark) Color(0xFFFFAE79) else Color(0xFFC45216),
        iconBackground = if (dark) Color(0xFF412F24) else Color(0xFFFFF0E6),
    )
}

@Composable
private fun SecurityOptionRow(
    @DrawableRes icon: Int,
    title: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    iconColor: Color = MaterialTheme.colorScheme.primary,
    iconBackground: Color = iconColor.copy(alpha = 0.1f),
    trailing: @Composable () -> Unit = { SecurityChevron() },
) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (compactScreenHeight || compact) 64.dp else 70.dp)
            .padding(horizontal = if (compact) 12.dp else 15.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 11.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 35.dp else 38.dp)
                .background(iconBackground, RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), tint = iconColor)
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                color = colors.onSurface,
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.listTitle,
            )

            if (description != null) {
                Text(
                    text = description,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        trailing()
    }
}

@Composable
private fun SecurityChevron() {
    Icon(painterResource(R.drawable.pp_right), null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.outline)
}

@Composable
internal fun Modifier.securitySurface(radius: Dp = 22.dp): Modifier {
    val colors = MaterialTheme.colorScheme
    val shadowColor = if (colors.isGraphite) Color.Black else Color(0x48132B60)

    return shadow(5.dp, RoundedCornerShape(radius), clip = true, ambientColor = shadowColor, spotColor = shadowColor)
        .background(colors.surface)
}

@Composable
internal fun Modifier.securityButton(onClick: () -> Unit, radius: Dp = 22.dp, enabled: Boolean = true): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.977f else 1f, tween(145), label = "Нажатие карточки")

    val scaled = graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }

    return scaled.securitySurface(radius).clickable(
        enabled = enabled,
        interactionSource = interactions,
        indication = LocalIndication.current,
        role = Role.Button,
        onClick = onClick,
    )
}
