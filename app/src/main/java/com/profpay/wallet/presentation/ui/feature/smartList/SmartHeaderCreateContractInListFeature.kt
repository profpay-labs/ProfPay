package com.profpay.wallet.presentation.ui.feature.smartList

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.isGraphite

@Composable
internal fun SmartHeaderCreateContractInListFeature(
    walletName: String,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(start = 20.dp, end = 20.dp, bottom = 23.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 18.dp)) {
            val compact = maxWidth.value / LocalDensity.current.fontScale < 280f
            val illustrationWidth = (maxWidth * if (compact) 0.29f else 0.34f).coerceAtMost(119.dp)

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(painterResource(R.drawable.pp_nav_wallet), null, Modifier.size(17.dp))
                        Text(
                            walletName.ifBlank { "Кошелёк" },
                            style = MaterialTheme.typography.bodyMedium,
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        "Контракт\nне создан",
                        style = MaterialTheme.typography.headlineLarge,
                        fontSize = if (compact) 23.sp else 29.sp,
                        lineHeight = if (compact) 28.sp else 33.sp,
                        letterSpacing = (-1).sp,
                    )
                }

                ContractLayers(Modifier.width(illustrationWidth))
            }
        }

        ContractAction("Создать контракт", onCreate) {
            Icon(Icons.Default.Add, null, Modifier.size(21.dp))
        }
    }
}

@Composable
internal fun ContractAction(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (colors.isGraphite) colors.primary else Color.White,
        contentColor = if (colors.isGraphite) colors.onPrimary else colors.primary,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            icon()
            Text(title, style = MaterialTheme.typography.bodySmall, fontSize = 15.sp, textAlign = TextAlign.Center)
        }
    }
}
