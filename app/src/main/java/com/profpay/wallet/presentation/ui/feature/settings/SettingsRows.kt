package com.profpay.wallet.presentation.ui.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.greenColor

@Composable
internal fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(start = 57.dp, end = 15.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun SettingsRow(
    @DrawableRes icon: Int,
    title: String,
    value: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    active: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)

    Row(
        modifier = Modifier.fillMaxWidth().then(action).heightIn(min = 53.dp)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIcon(icon, tint)

        BoxWithConstraints(Modifier.weight(1f).padding(start = 12.dp)) {
            // На узком экране значение уходит под заголовок, не сжимая его до нескольких букв.
            if (value != null && maxWidth / LocalDensity.current.fontScale < 221.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SettingsTitle(title)
                    SettingsValue(value, active)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsTitle(title, Modifier.weight(1f))
                    if (value != null) SettingsValue(value, active)
                }
            }
        }

        if (onClick != null) {
            Icon(
                painterResource(R.drawable.pp_right),
                contentDescription = null,
                modifier = Modifier.padding(start = 4.dp).size(17.dp),
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsValue(value: String, active: Boolean) {
    val colors = MaterialTheme.colorScheme

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (active) Box(Modifier.size(6.dp).background(colors.greenColor, CircleShape))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            color = if (active) colors.greenColor else colors.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SettingsSwitch(
    @DrawableRes icon: Int,
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 54.dp)
            .padding(start = 14.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIcon(icon, MaterialTheme.colorScheme.primary)

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsTitle(title)
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsIcon(@DrawableRes icon: Int, tint: Color) {
    Box(
        modifier = Modifier.size(32.dp).background(tint.copy(alpha = 0.1f), RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(19.dp), tint = tint)
    }
}

@Composable
private fun SettingsTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun DocumentRow(@DrawableRes icon: Int, title: String) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(19.dp), tint = color)
        }

        Text(
            text = title,
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
