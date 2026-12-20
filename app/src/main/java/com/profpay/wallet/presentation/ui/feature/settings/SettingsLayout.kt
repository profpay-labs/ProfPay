package com.profpay.wallet.presentation.ui.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.connection.ConnectionCapsule
import com.profpay.wallet.presentation.ui.connection.LocalConnection

@Composable
internal fun SettingsLayout(
    title: String,
    onBack: (() -> Unit)? = null,
    profile: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    CustomScaffoldWallet(headerHeight = 240.dp) { bottom ->
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().statusBarsPadding()) {
                if (onBack == null) {
                    Text(
                        text = title,
                        modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 8.dp, end = if (LocalConnection.current.issue == null) 0.dp else 124.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                    )
                } else {
                    SettingsBackBar(title, onBack)
                }

                if (onBack == null) {
                    ConnectionCapsule(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
                }
            }

            SuccessCapsuleSpace()

            BoxWithConstraints(Modifier.fillMaxSize()) {
                val viewport = maxHeight

                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = viewport)) {
                    profile?.invoke()

                    Column(
                        modifier = Modifier.fillMaxWidth()
                            .background(colors.background, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                            .padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 18.dp + bottom.dp),
                        verticalArrangement = Arrangement.spacedBy(19.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        content = content,
                    )

                    Spacer(Modifier.weight(1f).fillMaxWidth().background(colors.background))
                }
            }
        }
    }
}

@Composable
internal fun SettingsBackBar(title: String, onBack: () -> Unit, contentColor: Color = Color.White) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(painterResource(R.drawable.pp_back), "Назад", tint = contentColor)
        }

        ConnectionCapsule(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), compact = true)

        Text(
            text = title,
            modifier = Modifier.padding(horizontal = if (LocalConnection.current.issue == null) 48.dp else 60.dp, vertical = 8.dp),
            color = contentColor,
            style = MaterialTheme.typography.bodyLarge,
            fontSize = 17.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun SettingsIntro(@DrawableRes icon: Int, title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier.size(90.dp)
                .border(1.dp, colors.primary.copy(alpha = 0.08f), CircleShape)
                .padding(6.dp)
                .border(1.dp, colors.primary.copy(alpha = 0.18f), CircleShape)
                .padding(8.dp)
                .background(colors.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(33.dp), tint = colors.primary)
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = colors.onBackground,
        )

        Text(
            text = subtitle,
            modifier = Modifier.widthIn(max = 270.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun SettingsGroup(
    title: String? = null,
    note: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (title != null) {
            Text(
                text = title,
                modifier = Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface),
            content = content,
        )

        if (note != null) {
            Text(
                text = note,
                modifier = Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
