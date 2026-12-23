package com.profpay.core.ui.components.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.core.ui.R as UiR

@Composable
fun BackTitleBar(
    title: String,
    onBack: () -> Unit,
    contentColor: Color = Color.White,
    hasConnectionIssue: Boolean = false,
    connectionIndicator: @Composable (Modifier) -> Unit = {},
) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(painterResource(UiR.drawable.pp_ui_back), stringResource(UiR.string.pp_ui_back_label), tint = contentColor)
        }

        connectionIndicator(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))

        Text(
            text = title,
            modifier = Modifier.padding(horizontal = if (hasConnectionIssue) 60.dp else 48.dp, vertical = 8.dp),
            color = contentColor,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
    }
}
