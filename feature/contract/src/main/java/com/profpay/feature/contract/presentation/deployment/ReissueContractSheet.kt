package com.profpay.feature.contract.presentation.deployment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReissueContractSheet(
    commission: BigDecimal,
    canSubmit: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val coroutineScope = rememberCoroutineScope()
    val sheetState =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { true },
        )

    ModalBottomSheet(
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { Box(modifier = Modifier) },
        modifier = Modifier.height(IntrinsicSize.Min),
        onDismissRequest = {
            coroutineScope.launch {
                sheetState.hide()
                delay(400.milliseconds)
                onDismiss()
            }
        },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
            Row(
                modifier = Modifier.padding(top = 16.dp, start = 16.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Перевыпуск контракта",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                modifier =
                    Modifier
                        .padding(horizontal = 16.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Row(
                    modifier =
                        Modifier
                            .padding(vertical = 18.dp, horizontal = 16.dp)
                            .fillMaxWidth(),
                ) {
                    Text(
                        text =
                            "Вы можете перевыпустить смарт-контракт в случае если он был загрязнен " +
                                "криптовалютой или по иной причине.\n" +
                                "Для перевыпуска Вам необходимо завершить все активные сделки и не открывать новые.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                modifier =
                    Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 4.dp, top = 8.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
            ) {
                Row(
                    modifier =
                        Modifier
                            .padding(18.dp)
                            .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = "Комиссия:", fontWeight = FontWeight.SemiBold)
                    Row {
                        Text(text = "$commission ")
                        Text(text = "TRX", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Button(
                enabled = canSubmit,
                onClick = onConfirm,
                modifier =
                    Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .fillMaxWidth(),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Подтвердить",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}
