package com.profpay.wallet.presentation.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.SeedActionButton
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.SeedPhraseCard
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.SeedSafetySheet
import com.profpay.wallet.presentation.ui.theme.isGraphite

private enum class GuideAction { Read, Verify }

@Composable
internal fun CreateNewWalletWidget(
    words: List<String>,
    goToBack: () -> Unit,
    goToSeedPhraseConfirmation: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var revealed by remember(words) { mutableStateOf(false) }
    var acknowledged by remember(words) { mutableStateOf(false) }
    var guide by remember(words) { mutableStateOf<GuideAction?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        revealed = false
        guide = null
    }

    fun verify() {
        if (!revealed) return

        revealed = false
        goToSeedPhraseConfirmation()
    }

    SeedStepLayout(
        step = 1,
        onBack = goToBack,
        modifier = modifier,
        header = { SeedHeader(it) },
    ) { compact, availableHeight ->
        Column(
            Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
        ) {
            Text(
                "Важны все 12 слов и их порядок.",
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 16.sp,
                color = colors.onSurfaceVariant,
            )

            SeedPhraseCard(
                words = words,
                revealed = revealed && guide == null,
                rowHeight = (availableHeight * 0.054f).coerceIn(38.dp, 52.dp),
                onReveal = { revealed = true },
                onHide = { revealed = false },
                onCopy = onCopy,
            )
        }

        Spacer(Modifier.weight(1f))

        Column(
            Modifier.widthIn(max = 500.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 16.dp),
        ) {
            Surface(
                onClick = { guide = GuideAction.Read },
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.pp_settings_verified), null, Modifier.size(23.dp), colors.primary)
                    Text(
                        "Как хранить seed-фразу",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        fontSize = if (compact) 15.sp else 16.sp,
                    )
                    Icon(painterResource(R.drawable.pp_right), null, Modifier.size(19.dp), colors.onSurfaceVariant)
                }
            }

            SeedActionButton(
                label = "Я записал фразу",
                enabled = revealed,
                onClick = {
                    if (acknowledged) verify() else guide = GuideAction.Verify
                },
            )
        }
    }

    guide?.let { action ->
        SeedSafetySheet(
            confirmLabel = if (action == GuideAction.Verify) "Перейти к проверке" else "Понятно",
            onDismiss = { guide = null },
            onConfirm = {
                guide = null
                acknowledged = true
                if (action == GuideAction.Verify) verify()
            },
        )
    }
}

@Composable
private fun SeedHeader(compact: Boolean) {
    val dark = MaterialTheme.colorScheme.isGraphite

    Row(
        Modifier
            .widthIn(max = 500.dp)
            .fillMaxWidth()
            .padding(start = 22.dp, end = 12.dp, top = if (compact) 2.dp else 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "Запишите\nseed-фразу",
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.displayMedium.copy(
                color = Color.White,
                lineHeight = 1.1.em,
                letterSpacing = (-0.035).em,
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 32.sp),
            maxLines = 2,
        )

        Image(
            painterResource(if (dark) R.drawable.seed_notebook_mint else R.drawable.seed_notebook_blue),
            contentDescription = null,
            modifier = Modifier.fillMaxWidth(0.42f).heightIn(max = if (compact) 108.dp else 144.dp),
        )
    }
}
