package com.profpay.feature.contract.presentation.overview.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.profpay.feature.contract.R
import com.profpay.wallet.presentation.ui.theme.compactScreenHeight

@Composable
internal fun EmptyDeals(onOpenBot: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val compact = compactScreenHeight
    val flight = rememberInfiniteTransition(label = "Самолётик")
    val scale = flight.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "Пульсация",
    )

    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = if (compact) 12.dp else 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            DealPlane(
                Modifier
                    .widthIn(max = if (compact) 136.dp else 218.dp)
                    .fillMaxWidth()
                    .clearAndSetSemantics { }
                    .clickable(onClick = onOpenBot)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
            )

            Text(
                text = "Сделок пока нет",
                modifier = Modifier.padding(top = 11.dp),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "Создайте первую сделку в боте ProfPay.\nОна появится здесь.",
                modifier = Modifier.padding(top = 8.dp, bottom = if (compact) 12.dp else 22.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Surface(
                onClick = onOpenBot,
                modifier = Modifier.widthIn(max = 296.dp).fillMaxWidth(),
                color = colors.primaryContainer,
                contentColor = colors.primary,
                shape = MaterialTheme.shapes.medium,
            ) {
                Row(
                    modifier = Modifier.heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.icon_telegram), null, Modifier.size(18.dp))
                    Text("Открыть Telegram-бота", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
