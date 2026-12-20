package com.profpay.wallet.presentation.ui.screens.settings

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.profpay.core.common.WalletSpace
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.feature.settings.SecurityDevicesCard
import com.profpay.wallet.presentation.ui.feature.settings.SettingsBackBar
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.security.EmergencyPrivacy

@Composable
fun SettingsSecurityScreen(
    goToBack: () -> Unit,
    goToLock: () -> Unit,
    goToEmergency: (() -> Unit)? = null,
    goToDevices: (() -> Unit)? = null,
) {
    val preferences = sharedPref()
    val showBiometry = !EmergencyPrivacy.active(LocalContext.current) &&
        !preferences.booleanSetting(BIOMETRY_HIDDEN, false)
    val biometry = if (showBiometry) preferences.booleanSetting(BIOMETRIC_LOGIN, true) else null
    val emergency = if (WalletSpace.current == WalletSpace.Primary) goToEmergency else null

    SecurityLayout(
        header = { SettingsBackBar("Безопасность", goToBack, MaterialTheme.colorScheme.onBackground) },
    ) { compact, available ->
        if (goToDevices != null) {
            SecurityDevicesCard(
                compact = compact,
                modifier = Modifier.fillMaxWidth().securityButton(goToDevices, radius = 25.dp),
            )
        }

        SecuritySection("Вход в кошелёк") {
            LoginOptions(
                biometry = biometry,
                inline = biometry == null || available < 250.dp,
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
    content: @Composable ColumnScope.(compact: Boolean, available: Dp) -> Unit,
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

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .walletNavigationPadding()
                    .padding(start = inset, end = inset, top = 9.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(sectionSpacing),
            ) {
                content(compact, available)
            }
        }
    }
}

@Composable
private fun SecuritySection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            letterSpacing = (-0.44).sp,
            lineHeight = 21.sp,
        )

        content()
    }
}

@Composable
private fun LoginOptions(
    biometry: Boolean?,
    inline: Boolean,
    compact: Boolean,
    onBiometryChange: (Boolean) -> Unit,
    onPin: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        maxItemsInEachRow = if (inline) 1 else 2,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (biometry != null) {
            LoginTile(
                icon = R.drawable.pp_settings_finger,
                title = "Биометрия",
                inline = inline,
                compact = compact,
                modifier = Modifier
                    .weight(1f)
                    .securitySurface()
                    .toggleable(value = biometry, role = Role.Switch, onValueChange = onBiometryChange),
            ) {
                BiometrySwitch(biometry)
            }
        }

        LoginTile(
            icon = R.drawable.pp_settings_lock,
            title = if (inline) "Сменить PIN-код" else "Сменить PIN",
            inline = inline,
            compact = compact,
            modifier = Modifier.weight(1f).securityButton(onPin),
        ) {
            SecurityChevron()
        }
    }
}

@Composable
private fun LoginTile(
    @DrawableRes icon: Int,
    title: String,
    inline: Boolean,
    compact: Boolean,
    modifier: Modifier,
    trailing: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val inset = if (compact) 12.dp else 15.dp
    val tile = modifier.heightIn(min = if (inline) 72.dp else 110.dp).padding(inset)

    if (inline) {
        Row(tile, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(icon), null, Modifier.size(27.dp), tint = colors.primary)
            SecurityLabel(title, compact, Modifier.weight(1f))
            trailing()
        }
    } else {
        Column(tile, verticalArrangement = Arrangement.SpaceBetween) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(icon), null, Modifier.size(27.dp), tint = colors.primary)
                trailing()
            }

            SecurityLabel(title, compact, Modifier.padding(top = 17.dp))
        }
    }
}

@Composable
private fun BiometrySwitch(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val inactive = if (colors.isGraphite) Color(0xFF59636D) else Color(0xFFB5BFD0)
    val progress = animateFloatAsState(if (checked) 1f else 0f, tween(230), label = "Биометрия")

    Spacer(
        Modifier.size(44.dp, 26.dp).drawBehind {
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
    val colors = MaterialTheme.colorScheme
    val dark = colors.isGraphite

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .securityButton(onClick)
            .heightIn(min = 75.dp)
            .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 13.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 33.dp else 37.dp)
                .background(if (dark) Color(0xFF422F26) else Color(0xFFFFF0E6), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.pp_security_emergency),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = if (dark) Color(0xFFFFAE83) else Color(0xFFB95427),
            )
        }

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SecurityLabel("Экстренный доступ", compact)
            Text(
                text = "Скрытый кошелёк и код удаления",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = if (compact) 12.sp else 12.5.sp,
                lineHeight = 18.sp,
            )
        }

        SecurityChevron()
    }
}

@Composable
private fun SecurityLabel(title: String, compact: Boolean, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyLarge,
        fontSize = if (compact) 13.5.sp else 15.sp,
        letterSpacing = (-0.36).sp,
        lineHeight = 20.sp,
    )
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
internal fun Modifier.securityButton(onClick: () -> Unit, radius: Dp = 22.dp): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.977f else 1f, tween(145), label = "Нажатие карточки")

    val scaled = graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }

    return scaled.securitySurface(radius).clickable(
        interactionSource = interactions,
        indication = LocalIndication.current,
        role = Role.Button,
        onClick = onClick,
    )
}
