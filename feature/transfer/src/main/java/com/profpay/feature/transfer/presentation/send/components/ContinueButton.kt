package com.profpay.feature.transfer.presentation.send.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.feature.transfer.R
import com.profpay.wallet.presentation.ui.extensions.protectFromTapjacking
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.core.ui.R as UiR

@Composable
internal fun ContinueButton(
    onClick: () -> Unit,
    isButtonEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val gradient = if (colors.isGraphite) {
        Brush.linearGradient(listOf(Color(0xFFA0F7D8), Color(0xFF66DEB6)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF3C72FA), Color(0xFF184BD3)))
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compactScreenHeight) 6.dp else 11.dp),
    ) {
        Button(
            onClick = onClick,
            enabled = isButtonEnabled,
            modifier = Modifier
                .protectFromTapjacking()
                .fillMaxWidth()
                .heightIn(min = 51.dp)
                .then(if (isButtonEnabled) Modifier.background(gradient, shape) else Modifier),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = colors.onPrimary,
                disabledContentColor = colors.onSurfaceVariant,
            ),
            shape = shape,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.transfer_continue), style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(UiR.drawable.pp_ui_forward), null, Modifier.size(21.dp))
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(UiR.drawable.pp_ui_settings_verified), null, Modifier.size(15.dp), colors.onSurfaceVariant)
            Text(
                text = stringResource(R.string.transfer_continue_explanation),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
