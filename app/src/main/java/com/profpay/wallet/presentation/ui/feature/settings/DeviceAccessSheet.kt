package com.profpay.wallet.presentation.ui.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.SecureFlagPolicy
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.isGraphite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeviceAccessSheet(
    title: String,
    onDismiss: () -> Unit,
    illustration: (@Composable () -> Unit)? = null,
    securePolicy: SecureFlagPolicy = SecureFlagPolicy.Inherit,
    titleAlign: TextAlign = TextAlign.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        properties = ModalBottomSheetDefaults.properties(securePolicy = securePolicy),
        containerColor = colors.surface,
        scrimColor = if (colors.isGraphite) Color(0x9C02070A) else Color(0x5E0A1837),
        shape = RoundedCornerShape(topStart = 29.dp, topEnd = 29.dp),
        dragHandle = null,
        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .animateContentSize(tween(240))
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(if (illustration == null) 10.dp else 14.dp),
        ) {
            Spacer(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(38.dp, 4.dp)
                    .background(colors.outlineVariant, RoundedCornerShape(4.dp)),
            )

            val heading: @Composable (Modifier) -> Unit = { modifier ->
                Text(
                    title,
                    modifier = modifier,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    textAlign = titleAlign,
                )
            }

            Box(Modifier.fillMaxWidth()) {
                if (illustration != null) {
                    illustration()
                } else {
                    heading(Modifier.align(Alignment.CenterStart).padding(end = 48.dp))
                }

                IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(painterResource(R.drawable.pp_close), "Закрыть", Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                }
            }

            if (illustration != null) heading(Modifier.fillMaxWidth())
            content()
        }
    }
}

@Composable
internal fun DeviceSheetIcon(@DrawableRes icon: Int, tint: Color = MaterialTheme.colorScheme.primary) {
    Box(
        modifier = Modifier.size(48.dp).background(tint.copy(alpha = .1f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(26.dp), tint = tint)
    }
}

@Composable
internal fun DeviceNote(text: String, warning: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    val background = when {
        !warning -> colors.surfaceVariant
        colors.isGraphite -> Color(0xFF422F21)
        else -> Color(0xFFFFF0DD)
    }
    val tone = if (colors.isGraphite) Color(0xFFFFC38C) else Color(0xFFA54C07)

    Row(
        modifier = Modifier.fillMaxWidth().background(background, RoundedCornerShape(15.dp)).padding(13.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            painterResource(if (warning) R.drawable.pp_security_emergency else R.drawable.pp_shield),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (warning) tone else colors.primary,
        )

        Text(
            text,
            color = if (warning) tone else colors.onSurfaceVariant,
            style = MaterialTheme.typography.detail,
        )
    }
}

@Composable
internal fun DeviceAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
