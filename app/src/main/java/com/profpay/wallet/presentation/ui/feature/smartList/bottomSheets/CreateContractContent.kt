package com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SwipeStyle
import com.profpay.wallet.presentation.ui.components.custom.SwipeToConfirm
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.ui.theme.isGraphite
import com.profpay.wallet.presentation.ui.widgets.dialog.AlertDialogWidget
import java.math.BigDecimal

@Composable
internal fun CreateContractContent(
    commission: BigDecimal?,
    loading: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var confirmDialog by remember(commission) { mutableStateOf(false) }

    val dark = MaterialTheme.colorScheme.isGraphite
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val compact = windowHeight < 640.dp

    val amount = remember(commission) { commission?.tokenAmount() }
    val details = updateTransition(expanded, label = "contractResources")

    val illustration by details.animateFloat({ tween(290) }, label = "contractArt") {
        if (it) 0.43f else 0.63f
    }
    val rotation = details.animateFloat({ tween(290) }, label = "contractChevron") {
        if (it) 180f else 0f
    }

    Column(modifier.padding(bottom = 18.dp)) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(start = 17.dp, end = 17.dp, top = 12.dp, bottom = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ContractHeader(onClose)

            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Image(
                    painterResource(if (dark) R.drawable.contract_prism_mint else R.drawable.contract_prism_blue),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 12.dp)
                        .width(minOf(maxWidth * illustration, if (compact) 128.dp else 225.dp))
                        .aspectRatio(244f / 189f),
                )
            }

            Text(
                text = "Комиссия за создание в\u00A0сети\u00A0TRON",
                style = MaterialTheme.typography.bodyMedium,
                color = if (dark) Color(0xFFDCFFF4) else Color(0xFFDFEBFF),
                textAlign = TextAlign.Center,
            )
            ContractFee(amount, loading, onRetry)

            val shape = RoundedCornerShape(17.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(Color.White.copy(alpha = if (dark) 0.07f else 0.12f))
                    .border(1.dp, Color.White.copy(alpha = 0.26f), shape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто" }
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(horizontal = 15.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(19.dp), tint = Color.White)
                    Text(
                        text = "За что комиссия?",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                    )
                    Icon(
                        painterResource(R.drawable.pp_down), null,
                        Modifier.size(19.dp).graphicsLayer { rotationZ = rotation.value },
                        tint = Color.White,
                    )
                }

                details.AnimatedVisibility(
                    visible = { it },
                    enter = expandVertically(tween(290)) + fadeIn(tween(210, 80)),
                    exit = shrinkVertically(tween(290)) + fadeOut(tween(160)),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp).padding(bottom = 15.dp)) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.25f))
                        ResourceRow(R.drawable.pp_power, "Energy", "Выполнение кода контракта")
                        ResourceRow(R.drawable.pp_bandwidth, "Bandwidth", "Передача данных транзакции")
                    }
                }
            }
        }

        // Изменение суммы прерывает незавершённый жест.
        key(commission) {
            SwipeToConfirm(
                enabled = commission != null && !confirmDialog,
                label = if (commission != null) "Сдвиньте для создания" else "Создать контракт",
                actionDescription = "Подтвердить создание контракта",
                onConfirm = onConfirm,
                onAccessibleConfirm = { confirmDialog = true },
                modifier = Modifier.padding(horizontal = 17.dp),
                style = SwipeStyle.OnGradient,
            )
        }
    }

    if (confirmDialog && amount != null) {
        AlertDialogWidget(
            onDismissRequest = { confirmDialog = false },
            onConfirmation = {
                confirmDialog = false
                onConfirm()
            },
            dialogTitle = "Создать контракт?",
            dialogText = "Комиссия за создание в сети TRON — $amount TRX.",
            textConfirmButton = "Создать",
            textDismissButton = "Отмена",
        )
    }
}

@Composable
private fun ContractHeader(onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = "Создание контракта",
            style = MaterialTheme.typography.titleMedium.copy(color = Color.White),
            autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = 22.sp),
            maxLines = if (LocalDensity.current.fontScale <= 1.15f) 1 else 2,
            modifier = Modifier.weight(1f).padding(start = 2.dp),
        )
        IconButton(onClick = onClose) {
            Icon(
                painterResource(R.drawable.pp_close),
                contentDescription = "Закрыть",
                tint = Color.White,
                modifier = Modifier
                    .size(32.dp)
                    .background(Color.White.copy(alpha = 0.12f), CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .padding(7.dp),
            )
        }
    }
}

@Composable
private fun ContractFee(amount: String?, loading: Boolean, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(top = 3.dp, bottom = 18.dp)
            .heightIn(min = 42.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when {
            amount != null -> BasicText(
                text = buildAnnotatedString {
                    append(amount)
                    withStyle(SpanStyle(fontSize = 0.65.em)) { append(" TRX") }
                },
                style = MaterialTheme.typography.displayMedium.copy(color = Color.White),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 34.sp),
            )
            loading -> Text("Рассчитываем…", style = MaterialTheme.typography.titleMedium, color = Color.White)
            else -> {
                Text("Не удалось рассчитать комиссию", color = Color.White, textAlign = TextAlign.Center)
                TextButton(onClick = onRetry) {
                    Text("Повторить расчёт", color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun ResourceRow(@DrawableRes icon: Int, name: String, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon), null,
            modifier = Modifier
                .size(34.dp)
                .background(Color.White.copy(alpha = 0.11f), RoundedCornerShape(12.dp))
                .padding(7.dp),
            tint = Color.White,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, color = Color.White, style = MaterialTheme.typography.bodySmall)
            Text(description, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.labelLarge)
        }
    }
}
