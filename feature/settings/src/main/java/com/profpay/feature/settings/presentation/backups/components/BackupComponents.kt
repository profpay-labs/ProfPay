package com.profpay.feature.settings.presentation.backups.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.feature.settings.R
import com.profpay.feature.settings.presentation.security.components.securitySurface
import com.profpay.wallet.presentation.ui.theme.compactAction
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.core.ui.R as UiR

val compactBackupLayout: Boolean
    @Composable get() = LocalConfiguration.current.screenHeightDp < 760

@Composable
internal fun BackupBanner(title: String, subtitle: String, badge: String, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.isGraphite
    val compact = compactBackupLayout
    val inset = if (compact) 11.dp else 17.dp
    val gradient = if (dark) {
        listOf(Color(0xFF17362F), Color(0xFF267A64))
    } else {
        listOf(Color(0xFF14368D), Color(0xFF3977FF))
    }

    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(gradient))
            .padding(start = 19.dp, end = 7.dp, top = inset, bottom = inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
            Row(
                Modifier.background(Color.White.copy(alpha = .14f), CircleShape).padding(10.dp, 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(UiR.drawable.pp_ui_shield), null, Modifier.size(14.dp), tint = Color.White)
                Spacer(Modifier.width(5.dp))
                Text(badge, color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Text(subtitle, color = Color.White, style = MaterialTheme.typography.detail)
        }

        BackupVault(Modifier.size(if (compact) 90.dp else 110.dp))
    }
}

@Composable
private fun BackupVault(modifier: Modifier) {
    val mint = MaterialTheme.colorScheme.isGraphite
    val top = if (mint) Color(0xFFADFDE1) else Color(0xFFB1E4FF)
    val base = if (mint) Color(0xFF299B87) else Color(0xFF4584FF)
    val ink = if (mint) Color(0xFF123D35) else Color(0xFF143891)

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val unit = size.minDimension / 100f
            fun hex(radius: Float) = Path().apply {
                val r = radius * unit
                moveTo(0f, -r)
                lineTo(.866f * r, -.5f * r)
                lineTo(.866f * r, .5f * r)
                lineTo(0f, r)
                lineTo(-.866f * r, .5f * r)
                lineTo(-.866f * r, -.5f * r)
                close()
            }

            translate(center.x, center.y) {
                for ((x, y) in listOf(-36 to -26, 34 to -27, -35 to 25, 34 to 26)) {
                    translate(x * unit, y * unit) {
                        drawPath(hex(13f), base.copy(alpha = .32f), style = Stroke(unit))
                    }
                }

                drawPath(hex(44f), top.copy(alpha = .28f), style = Stroke(unit))
                drawPath(hex(39f), base.copy(alpha = .65f), style = Stroke(1.6f * unit))
                drawPath(hex(33f), Brush.verticalGradient(listOf(Color.White, top, base), -32 * unit, 33 * unit))
                drawPath(hex(33f), Color.White, style = Stroke(1.6f * unit))
                drawPath(hex(25f), Brush.verticalGradient(listOf(top, base), -24 * unit, 24 * unit))
                drawPath(hex(25f), Color.White.copy(alpha = .65f), style = Stroke(unit))
            }
        }

        Icon(painterResource(UiR.drawable.pp_ui_settings_lock), null, Modifier.size(25.dp), tint = ink)
    }
}

@Composable
internal fun BackupIntro(title: String, subtitle: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        BackupVault(Modifier.size(if (compactBackupLayout) 86.dp else 100.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            subtitle, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@Composable
internal fun BackupGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    if (title != null) {
        Text(
            title, modifier = Modifier.padding(start = 3.dp, top = 5.dp),
            color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleSmall,
        )
    }

    val padding = if (compactBackupLayout) 1.dp else 3.dp
    Column(Modifier.fillMaxWidth().securitySurface().padding(vertical = padding), content = content)
}

@Composable
internal fun BackupRow(
    @DrawableRes icon: Int,
    title: String,
    detail: String,
    selected: Boolean? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val compact = compactBackupLayout
    val action = if (onClick == null) Modifier else Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    val selection = if (selected == null) Modifier else Modifier.semantics { this.selected = selected }

    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = if (compact) 56.dp else 70.dp)
            .then(action)
            .then(selection)
            .padding(15.dp, if (compact) 7.dp else 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackupRowLabel(icon, title, detail)

        if (selected != null) {
            androidx.compose.material3.RadioButton(selected, onClick = null, modifier = Modifier.size(21.dp))
        } else if (onClick != null) {
            Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(16.dp), tint = colors.outline)
        }
    }
}

@Composable
internal fun BackupRowIcon(@DrawableRes icon: Int) {
    val colors = MaterialTheme.colorScheme
    val size = if (compactBackupLayout) 35.dp else 39.dp

    Box(
        Modifier.size(size).background(colors.primary.copy(alpha = .095f), RoundedCornerShape(13.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (icon == R.drawable.pp_drive) {
            Image(painterResource(icon), null, Modifier.size(22.dp))
        } else {
            Icon(painterResource(icon), null, Modifier.size(21.dp), tint = colors.primary)
        }
    }
}

@Composable
internal fun RowScope.BackupRowLabel(@DrawableRes icon: Int, title: String, detail: String) {
    val colors = MaterialTheme.colorScheme

    BackupRowIcon(icon)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.listTitle, color = colors.onSurface)
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun BackupWarningIcon() {
    val dark = MaterialTheme.colorScheme.isGraphite
    val tint = if (dark) Color(0xFFFFAE79) else Color(0xFFC45216)
    val background = if (dark) Color(0xFF412F24) else Color(0xFFFFF0E6)

    Box(
        modifier = Modifier.size(34.dp, 36.dp).background(background, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(UiR.drawable.pp_ui_security_emergency), null, Modifier.size(19.dp), tint = tint)
    }
}

@Composable
internal fun BackupAction(title: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = if (danger) colors.error else colors.primary

    Button(
        onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(containerColor = background),
    ) {
        Text(title, style = MaterialTheme.typography.compactAction, textAlign = TextAlign.Center)
    }
}

internal fun Modifier.backupSummaryBackground(dark: Boolean): Modifier = drawWithCache {
    val base = if (dark) {
        listOf(Color(0xFF205146), Color(0xFF16322F))
    } else {
        listOf(Color(0xFF2052D0), Color(0xFF112E88))
    }
    val glow = if (dark) Color(0xFF287865) else Color(0xFF5084FF)
    val gradient = Brush.linearGradient(base)
    val light = Brush.radialGradient(
        listOf(glow, glow.copy(alpha = 0f)),
        center = Offset(0f, size.height * 1.15f),
        radius = size.width * 0.48f,
    )

    val ribbons = Path().apply {
        val x = size.width / 330f
        val y = size.height / 202f

        repeat(17) { i ->
            moveTo((210 + i * 6) * x, -32 * y)
            cubicTo((280 + i * 6) * x, 61 * y, (247 + i * 4) * x, 151 * y, (348 + i * 4) * x, 188 * y)
        }
    }

    onDrawBehind {
        drawRect(gradient)
        drawRect(light)
        drawPath(ribbons, Color.White, alpha = 0.1f, style = Stroke(0.5.dp.toPx()))
    }
}

@Composable
internal fun BackupPrimaryAction(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    busy: Boolean = false,
    icon: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val start = if (colors.isGraphite) Color(0xFFA0F7D8) else Color(0xFF3C72FA)
    val end = if (colors.isGraphite) Color(0xFF66DEB6) else Color(0xFF184BD3)
    val inactive = colors.onSurface.copy(alpha = 0.1f)

    val left by animateColorAsState(if (enabled || busy) start else inactive, tween(180), label = "Начало градиента")
    val right by animateColorAsState(if (enabled || busy) end else inactive, tween(180), label = "Конец градиента")

    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 49.dp)
            .background(Brush.horizontalGradient(listOf(left, right)), CircleShape),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = colors.onPrimary,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = if (busy) colors.onPrimary else colors.onSurfaceVariant,
        ),
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(8.dp))
        }

        Text(
            title,
            style = MaterialTheme.typography.compactAction,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun BackupLink(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, textAlign = TextAlign.Center)
    }
}
