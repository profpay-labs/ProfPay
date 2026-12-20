package com.profpay.wallet.presentation.ui.feature.wallet.send

import android.content.ClipData
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.ErrorSignal
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.greenColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun CardWithAddressForSendFromWallet(
    messages: WalletMessages,
    title: String,
    addressSending: String,
    onAddressChange: (String) -> Unit,
    warningAddress: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboard.current
    var pasteFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val hasAddress = addressSending.isNotEmpty()

    LaunchedEffect(pasteFailed, addressSending) {
        if (pasteFailed && addressSending.isEmpty()) delay(4_000)
        pasteFailed = false
    }

    Column(modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 3.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f, fill = false))
                if (hasAddress && !warningAddress) {
                    Icon(painterResource(R.drawable.pp_check), "Адрес корректен", Modifier.size(16.dp), colors.greenColor)
                }
            }

            if (hasAddress) {
                IconButton(
                    onClick = {
                        scope.launch {
                            val clip = ClipData.newPlainText("TRON", addressSending)
                            messages.copy(clipboard, clip, "Адрес скопирован")
                        }
                    },
                ) {
                    Icon(painterResource(R.drawable.pp_copy), "Скопировать адрес", Modifier.size(18.dp), colors.primary)
                }
            }
        }

        TextField(
            value = addressSending,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface, MaterialTheme.shapes.large)
                .heightIn(min = if (compactScreenHeight) 56.dp else 71.dp)
                .wrapContentHeight()
                .semantics { contentDescription = title },
            onValueChange = onAddressChange,
            placeholder = { Text("Введите адрес", style = MaterialTheme.typography.bodyMedium) },
            textStyle = MaterialTheme.typography.detail.copy(fontFamily = FontFamily.Monospace),
            shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
            isError = warningAddress,
            trailingIcon = {
                IconButton(
                    onClick = {
                        if (hasAddress) {
                            onAddressChange("")
                        } else {
                            scope.launch {
                                val text = try {
                                    clipboard.getClipEntry()?.clipData?.getItemAt(0)?.text?.toString()?.trim()
                                } catch (_: SecurityException) {
                                    null
                                }
                                if (text.isNullOrEmpty()) {
                                    pasteFailed = true
                                } else {
                                    onAddressChange(text)
                                }
                            }
                        }
                    },
                ) {
                    Icon(
                        painterResource(if (hasAddress) R.drawable.pp_close else R.drawable.pp_paste),
                        contentDescription = if (hasAddress) "Очистить адрес" else "Вставить адрес",
                        modifier = Modifier
                            .size(35.dp)
                            .background(if (hasAddress) colors.surfaceVariant else colors.primaryContainer, CircleShape)
                            .padding(8.dp),
                        tint = if (hasAddress) colors.onSurfaceVariant else colors.primary,
                    )
                }
            },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                errorContainerColor = Color.Transparent,
                errorTextColor = colors.error,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
            ),
        )

        if (warningAddress) {
            Text(
                text = "Проверьте адрес TRON",
                style = MaterialTheme.typography.labelMedium,
                color = colors.error,
                modifier = Modifier.padding(start = 3.dp, top = 5.dp),
            )
        }
        AnimatedVisibility(visible = pasteFailed && addressSending.isEmpty()) {
            ErrorSignal(
                title = "Не удалось вставить адрес",
                message = "В буфере обмена нет текста",
                onDismiss = { pasteFailed = false },
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}
