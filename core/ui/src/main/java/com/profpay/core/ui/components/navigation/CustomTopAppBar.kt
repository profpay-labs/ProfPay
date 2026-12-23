package com.profpay.core.ui.components.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.R
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.connection.LocalConnectionIndicator
import com.profpay.wallet.presentation.ui.components.custom.successCapsuleInset
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
fun CustomTopAppBar(
    title: String,
    modifier: Modifier = Modifier,
    goToBack: (() -> Unit)? = null,
    showNetwork: Boolean = false,
    onWalletClick: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val foreground = if (colors.isGraphite) colors.onBackground else Color.White

    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = successCapsuleInset()).statusBarsPadding()
            .padding(start = if (goToBack == null) 21.dp else 8.dp, end = if (actions == null) 20.dp else 8.dp)
            .heightIn(min = if (compactScreenHeight) 56.dp else 70.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (goToBack != null) {
            IconButton(onClick = goToBack) {
                Icon(painterResource(R.drawable.pp_ui_back), "Назад", tint = foreground)
            }
        }

        val selector = if (onWalletClick == null) Modifier else {
            Modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onWalletClick)
        }
        Box(Modifier.weight(1f)) {
            Row(
                modifier = selector.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = foreground,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = if (onWalletClick == null) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (onWalletClick != null) {
                    Spacer(Modifier.width(6.dp))
                    Icon(painterResource(R.drawable.pp_ui_down), null, Modifier.size(19.dp), tint = foreground)
                }
            }
        }

        if (onWalletClick == null) ConnectionCapsule(compact = actions != null || title.length > 18)

        if (showNetwork && (onWalletClick != null || LocalConnectionIndicator.current == null)) {
            Row(
                modifier = Modifier.padding(start = 8.dp)
                    .background(if (colors.isGraphite) colors.surfaceContainer else Color.White.copy(0.13f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(R.drawable.pp_ui_trx_tron), null, Modifier.size(18.dp))
                Text("TRON", style = MaterialTheme.typography.labelMedium, color = foreground)
            }
        }

        actions?.invoke()
    }
}
