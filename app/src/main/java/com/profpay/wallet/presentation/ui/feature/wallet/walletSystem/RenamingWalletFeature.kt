package com.profpay.wallet.presentation.ui.feature.wallet.walletSystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.profpay.wallet.R

private const val MaxNameLength = 20
private val Disallowed = Regex("[\"'\\\\<>;{}()\\r\\n]")

@Composable
internal fun RenameWallet(walletName: String, onRename: (String) -> Unit) {
    var name by remember(walletName) { mutableStateOf(walletName) }
    val trimmed = name.trim()
    val canSave = trimmed.isNotEmpty() && trimmed != walletName

    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.replace(Disallowed, "").take(MaxNameLength) },
            label = { Text("Название") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSave) onRename(trimmed) }),
            trailingIcon = {
                if (name.isNotEmpty()) {
                    IconButton(onClick = { name = "" }) {
                        Icon(painterResource(R.drawable.pp_close), contentDescription = "Очистить название")
                    }
                }
            },
        )

        Button(
            enabled = canSave,
            onClick = { onRename(trimmed) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
        ) {
            Text("Сохранить")
        }
    }
}
