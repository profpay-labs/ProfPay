package com.profpay.feature.contract.presentation.deal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.math.BigDecimal

@Composable
internal fun DealConfirmationContent(
    commission: BigDecimal,
    canSubmit: Boolean,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.fillMaxHeight(0.05f))

        Row(
            modifier =
                Modifier
                    .padding()
                    .fillMaxWidth(0.9f),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Комиссия",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(modifier = Modifier.fillMaxHeight(0.02f))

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
                        "Мы взымаем комиссию в TRX за выполнение функций контракта, " +
                            "чтобы компенсировать затраты, связанные с использованием ресурсов сети Tron, " +
                            "таких как Bandwidth и Energy. Эти ресурсы необходимы для выполнения операций, " +
                            "связанных с развертыванием и поддержкой смарт-контрактов.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            modifier =
                Modifier
                    .padding(vertical = 8.dp, horizontal = 16.dp),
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
                    Text(text = commission.toString())
                    Text(text = " TRX", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(
            modifier =
                Modifier
                    .height(IntrinsicSize.Min)
                    .padding(bottom = 16.dp)
                    .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onClose,
                modifier =
                    Modifier
                        .padding(start = 16.dp, end = 4.dp)
                        .height(IntrinsicSize.Max)
                        .weight(0.5f),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Закрыть",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Button(
                enabled = canSubmit,
                onClick = onConfirm,
                modifier =
                    Modifier
                        .padding(start = 4.dp, end = 16.dp)
                        .height(IntrinsicSize.Max)
                        .weight(0.5f),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    text = "Продолжить",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
