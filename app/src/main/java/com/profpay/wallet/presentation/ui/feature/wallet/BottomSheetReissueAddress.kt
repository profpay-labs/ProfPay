package com.profpay.wallet.presentation.ui.feature.wallet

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.AddressSheet

@Composable
internal fun ReissueAddressSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SystemAddressConfirmation(
        title = "Перевыпустить адрес?",
        message = "Системный адрес изменится для всех кошельков. Сохраните новую резервную копию " +
            "и используйте новый адрес для пополнений.",
        warning = "Убедитесь, что на текущем адресе нет токенов. При перевыпуске вы потеряете оставшиеся на нём средства.",
        confirmLabel = "Продолжить",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun CreateSystemAddressSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SystemAddressConfirmation(
        title = "Создать новый адрес?",
        message = "Если у вас есть резервная копия Системного TRX, восстановите адрес из файла.",
        warning = "Баланс старого адреса не перенесётся.",
        confirmLabel = "Создать",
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

    AddressSheet(title, onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 21.sp,
                color = colors.onSurfaceVariant,
            )

            Text(
                text = warning,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                lineHeight = 21.sp,
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                    shape = shape,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    colors = ButtonDefaults.textButtonColors(containerColor = colors.primaryContainer),
                ) {
                    Text("Отмена", style = MaterialTheme.typography.bodySmall)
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
                    Text(confirmLabel, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
