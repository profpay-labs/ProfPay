package com.profpay.feature.settings.presentation.security

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.navigation.BackTitleBar
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.feature.settings.presentation.security.components.SecurityBackupsCard
import com.profpay.feature.settings.presentation.security.components.SecurityDevicesCard
import com.profpay.feature.settings.presentation.security.components.SecurityLayout
import com.profpay.feature.settings.presentation.security.components.securityButton
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import com.profpay.core.ui.R as UiR

@Composable
fun SecurityScreen(
    frame: SettingsFrame,
    biometry: Boolean?,
    onBiometryChange: (Boolean) -> Unit,
    goToBack: () -> Unit,
    goToLock: () -> Unit,
    goToEmergency: (() -> Unit)? = null,
    goToDevices: (() -> Unit)? = null,
    goToBackups: (() -> Unit)? = null,
) {
    SecurityLayout(
        frame = frame,
        header = {
            BackTitleBar(
                title = stringResource(R.string.security_title),
                onBack = goToBack,
                contentColor = MaterialTheme.colorScheme.onBackground,
                hasConnectionIssue = frame.hasConnectionIssue,
                connectionIndicator = { frame.connectionIndicator(it, true) },
            )
        },
        sectionSpacing = if (compactScreenHeight) 14.dp else 20.dp,
    ) { compact, available ->
        if (goToDevices != null && goToBackups != null && available >= 270.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 12.dp),
            ) {
                val card = Modifier.weight(1f)

                SecurityDevicesCard(modifier = card.securityButton(goToDevices))
                SecurityBackupsCard(modifier = card.securityButton(goToBackups))
            }
        } else {
            // При крупном шрифте оставляем всю ширину для каждого действия.
            if (goToDevices != null) {
                SecurityDevicesCard(modifier = Modifier.fillMaxWidth().securityButton(goToDevices), inline = true)
            }

            if (goToBackups != null) {
                SecurityBackupsCard(modifier = Modifier.fillMaxWidth().securityButton(goToBackups), inline = true)
            }
        }

        SecuritySection(stringResource(R.string.security_login_section)) {
            LoginOptions(
                biometry = biometry,
                compact = compact,
                onBiometryChange = onBiometryChange,
                onPin = goToLock,
            )
        }

        if (goToEmergency != null) {
            SecuritySection(stringResource(R.string.security_emergency_section)) {
                EmergencyAccessRow(compact, goToEmergency)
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
                title = stringResource(R.string.security_biometry),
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
            icon = UiR.drawable.pp_ui_settings_lock,
            title = stringResource(R.string.security_change_pin),
            compact = compact,
            modifier = Modifier.clickable(role = Role.Button, onClick = onPin),
        )
    }
}

@Composable
private fun BiometrySwitch(checked: Boolean) {
    val colors = MaterialTheme.colorScheme
    val inactive = if (colors.isGraphite) Color(0xFF59636D) else Color(0xFFB5BFD0)
    val progress = animateFloatAsState(if (checked) 1f else 0f, tween(230), label = stringResource(R.string.security_biometry))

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
        icon = UiR.drawable.pp_ui_security_emergency,
        title = stringResource(R.string.security_emergency),
        description = stringResource(R.string.security_emergency_subtitle),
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
    Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.outline)
}
