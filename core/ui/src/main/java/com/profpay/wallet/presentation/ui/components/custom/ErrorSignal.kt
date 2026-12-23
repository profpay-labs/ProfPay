package com.profpay.wallet.presentation.ui.components.custom

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.R
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.theme.paragraph
import com.profpay.wallet.presentation.ui.theme.sectionTitle

class SignalAction(val label: String, val onClick: () -> Unit, val retry: Boolean = false)

@Composable
fun ErrorSignal(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.pp_ui_error_hex,
    action: SignalAction? = null,
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(21.dp),
        color = colors.surface,
        shadowElevation = 6.dp,
    ) {
        BoxWithConstraints {
            // Внутри прокручиваемой формы весь текст движется вместе с полями.
            val overflow = if (this.constraints.hasBoundedHeight) {
                Modifier.verticalScroll(rememberScrollState())
            } else {
                Modifier
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .then(overflow)
                    .padding(start = 16.dp, top = 17.dp, end = 16.dp, bottom = if (action == null) 17.dp else 6.dp),
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier
                        .size(46.dp)
                        .background(if (colors.isGraphite) Color(0xFF3D282E) else Color(0xFFFFF0F2), CircleShape)
                        .padding(10.dp),
                    tint = colors.error,
                )
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        text = title,
                        modifier = Modifier.padding(end = 32.dp),
                        style = MaterialTheme.typography.sectionTitle,
                        color = colors.onSurface,
                    )
                    Text(
                        text = message,
                        modifier = Modifier.padding(top = 5.dp, end = 10.dp),
                        style = MaterialTheme.typography.paragraph,
                        color = colors.onSurfaceVariant,
                    )
                    if (action != null) {
                        TextButton(onClick = action.onClick, contentPadding = PaddingValues(0.dp)) {
                            if (action.retry) {
                                Icon(painterResource(R.drawable.pp_ui_sync), null, Modifier.padding(end = 7.dp).size(19.dp))
                            }
                            Text(action.label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall)
                            if (!action.retry) {
                                Icon(painterResource(R.drawable.pp_ui_forward), null, Modifier.padding(start = 7.dp).size(19.dp))
                            }
                        }
                    }
                }
            }

            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(
                    painterResource(R.drawable.pp_ui_close),
                    stringResource(R.string.ui_action_close),
                    Modifier.size(18.dp),
                    colors.onSurfaceVariant,
                )
            }
        }
    }
}
