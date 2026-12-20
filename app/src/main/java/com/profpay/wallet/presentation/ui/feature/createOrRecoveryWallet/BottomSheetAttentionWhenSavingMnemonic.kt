package com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.theme.isGraphite
import kotlinx.coroutines.launch

private val safetyRules = listOf(
    "ProfPay не видит вашу фразу. Поддержка никогда её не попросит.",
    "Запишите слова на бумаге по порядку. Не делайте скриншот.",
    "Храните запись там, где её найдёте только вы.",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeedSafetySheet(
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val availableHeight = windowHeight - topInset
    val compact = availableHeight < 600.dp || LocalDensity.current.fontScale > 1.2f

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        modifier = Modifier.heightIn(max = availableHeight),
        windowInsets = WindowInsets(0, 0, 0, 0),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        tonalElevation = 0.dp,
        scrimColor = Color(0x70040D27),
        containerColor = colors.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth()) {
                SeedLockArtwork(Modifier.align(Alignment.TopCenter).height(if (compact) 64.dp else 104.dp))

                IconButton(
                    onClick = {
                        scope.launch {
                            sheet.hide()
                            onDismiss()
                        }
                    },
                    modifier = Modifier.align(Alignment.TopEnd),
                ) {
                    Icon(painterResource(R.drawable.pp_close), "Закрыть памятку", tint = colors.onSurfaceVariant)
                }
            }

            Text(
                text = "Никому не сообщайте\nseed-фразу",
                modifier = Modifier.padding(top = 12.dp, bottom = if (compact) 12.dp else 22.dp),
                style = MaterialTheme.typography.headlineSmall,
                lineHeight = 1.14.em,
                color = colors.onBackground,
                textAlign = TextAlign.Center,
            )

            Surface(color = colors.surface, shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    safetyRules.forEachIndexed { index, rule ->
                        if (index > 0) HorizontalDivider(color = colors.outlineVariant)

                        Row(
                            Modifier.padding(vertical = if (compact) 12.dp else 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            SeedIndex(index + 1)
                            Text(rule, style = MaterialTheme.typography.bodyMedium, fontSize = 15.sp, lineHeight = 1.4.em)
                        }
                    }
                }
            }

            SeedActionButton(
                label = confirmLabel,
                modifier = Modifier.padding(top = if (compact) 16.dp else 24.dp),
                onClick = {
                    scope.launch {
                        sheet.hide()
                        if (!sheet.isVisible) onConfirm()
                    }
                },
            )
        }
    }
}

@Composable
internal fun SeedActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val disabled = if (colors.isGraphite) colors.surfaceContainerHigh else colors.outlineVariant
    val start = if (colors.isGraphite) Color(0xFF90F5D2) else Color(0xFF376FFF)
    val end = if (colors.isGraphite) Color(0xFF67DBB6) else Color(0xFF194BD8)

    val left by animateColorAsState(if (enabled) start else disabled, label = "SeedActionStart")
    val right by animateColorAsState(if (enabled) end else disabled, label = "SeedActionEnd")

    val shape = RoundedCornerShape(18.dp)

    Button(
        enabled = enabled,
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(Brush.horizontalGradient(listOf(left, right)), shape),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = colors.onSurfaceVariant,
        ),
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, fontSize = 17.sp, textAlign = TextAlign.Center)
        Icon(painterResource(R.drawable.pp_forward), null, Modifier.padding(start = 10.dp).size(20.dp))
    }
}
