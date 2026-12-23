package com.profpay.feature.wallet.presentation.systemtrx.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.components.sheet.DetailBottomSheet
import com.profpay.feature.wallet.R

@Composable
internal fun ReissueAddressSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SystemAddressConfirmation(
        title = stringResource(R.string.system_trx_replace_title),
        message = stringResource(R.string.system_trx_replace_description),
        warning = stringResource(R.string.system_trx_replace_warning),
        confirmLabel = stringResource(R.string.system_trx_continue),
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun CreateSystemAddressSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SystemAddressConfirmation(
        title = stringResource(R.string.system_trx_create_title),
        message = stringResource(R.string.system_trx_create_description),
        warning = stringResource(R.string.system_trx_create_warning),
        confirmLabel = stringResource(R.string.system_trx_create),
        confirmColor = MaterialTheme.colorScheme.primary,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
private fun SystemAddressConfirmation(
    title: String,
    message: String,
    warning: String,
    confirmLabel: String,
    confirmColor: Color,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)

    DetailBottomSheet(title, onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )

            Text(
                text = warning,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                    shape = shape,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    colors = ButtonDefaults.textButtonColors(containerColor = colors.primaryContainer),
                ) {
                    Text(stringResource(R.string.system_trx_cancel), style = MaterialTheme.typography.labelLarge)
                }

                Button(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                    shape = shape,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = confirmColor,
                        contentColor = contentColorFor(confirmColor),
                    ),
                ) {
                    Text(confirmLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
