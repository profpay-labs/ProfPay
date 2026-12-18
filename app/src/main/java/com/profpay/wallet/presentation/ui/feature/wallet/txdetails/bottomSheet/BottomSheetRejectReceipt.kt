package com.profpay.wallet.presentation.ui.feature.wallet.txdetails.bottomSheet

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.converter.toSunAmount
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.connection.title
import com.profpay.wallet.presentation.ui.extensions.protectFromTapjacking
import com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet.ContentBottomSheetTransferProcessing
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.WalletAddressViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun bottomSheetRejectReceipt(
    viewModel: WalletAddressViewModel,
    addressWithTokens: AddressWithTokensLocal?,
    messages: WalletMessages,
    tokenName: String,
): Pair<Boolean, (Boolean) -> Unit> {
    val sheetState =
        rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { true },
        )

    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    val keyboardController = LocalSoftwareKeyboardController.current

    val (isOpenSheet, setIsOpenSheet) = remember { mutableStateOf(false) }
    val (isConfirmTransaction, setIsConfirmTransaction) = remember { mutableStateOf(false) }

    var valueAmount by remember { mutableStateOf("") }
    val uiEvent by viewModel.uiEventTransfer.collectAsStateWithLifecycle()

    fun resetUI() {
        viewModel.consumeTransferEvent()
        setIsOpenSheet(false)
        setIsConfirmTransaction(false)
    }

    if (isOpenSheet && addressWithTokens != null) {
        val issue = LocalConnection.current.issue
        val source = addressWithTokens
        var addressSending by remember { mutableStateOf(source.address.address) }
        val tokenEntity = source.tokens.firstOrNull { it.tokenName == tokenName }
        LaunchedEffect(tokenEntity?.tokenId) {
            if (valueAmount.isEmpty() && tokenEntity != null) {
                valueAmount = tokenEntity.availableBalance.toTokenAmount().toPlainString()
            }
        }

        val amount = valueAmount.toBigDecimalOrNull()
        var quote by remember(issue, valueAmount, addressSending) {
            mutableStateOf<CommissionUiState>(CommissionUiState.Idle)
        }

        // Изменение сети, адреса или суммы сразу делает старую комиссию недействительной.
        LaunchedEffect(issue, valueAmount, addressSending) {
            if (issue != null || isConfirmTransaction) return@LaunchedEffect
            if (amount == null || amount.signum() <= 0) return@LaunchedEffect
            quote = CommissionUiState.Loading
            quote = viewModel.requestCommission(source, tokenName, valueAmount, addressSending)
        }

        val result = quote.resultOrNull
        val fee = result?.commission?.toBigIntegerOrNull()?.takeIf { it.signum() >= 0 }

        LaunchedEffect(uiEvent) {
            when (uiEvent) {
                is TransferUiEvent.Success -> {
                    messages.success("Отправлено $valueAmount $tokenName")
                    resetUI()
                }
                is TransferUiEvent.Pending -> {
                    val pending = uiEvent as TransferUiEvent.Pending
                    messages.notices.showInfoSnackbar("Статус перевода", pending.message, "Закрыть")
                    resetUI()
                }
                is TransferUiEvent.Error -> {
                    val e = uiEvent as TransferUiEvent.Error
                    messages.critical(
                        "Перевод валюты невозможен",
                        e.message,
                    )
                    resetUI()
                }
                TransferUiEvent.Idle, TransferUiEvent.Loading -> Unit
            }
        }

        ModalBottomSheet(
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = { Box(modifier = Modifier) },
            modifier = Modifier.height(IntrinsicSize.Min),
            onDismissRequest = {
                keyboardController?.hide()
                setIsOpenSheet(false)
            },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
            ) {
                if (!isConfirmTransaction) {
                    Row(
                        modifier = Modifier.padding(top = 16.dp, start = 16.dp),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Отправить",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        modifier =
                            Modifier
                                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                                .fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier,
                            colors =
                                CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ),
                        ) {
                            TextField(
                                value = addressSending,
                                modifier =
                                    Modifier
                                        .fillMaxWidth(),
                                placeholder = { Text(text = "Введите адрес") },
                                shape = MaterialTheme.shapes.small.copy(),
                                onValueChange = {
                                    addressSending = it
                                },
                                trailingIcon = {
                                    Card(
                                        shape = RoundedCornerShape(5.dp),
                                        modifier = Modifier.padding(end = 8.dp),
                                        onClick = {
                                            scope.launch {
                                                val clipEntry = clipboard.getClipEntry()
                                                val pastedText =
                                                    clipEntry
                                                        ?.clipData
                                                        ?.getItemAt(0)
                                                        ?.text
                                                        ?.toString()

                                                if (!pastedText.isNullOrBlank()) {
                                                    addressSending = pastedText
                                                }
                                            }
                                        },
                                    ) {
                                        Text(
                                            "Paste",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier =
                                                Modifier.padding(
                                                    horizontal = 12.dp,
                                                    vertical = 8.dp,
                                                ),
                                        )
                                    }
                                },
                                colors =
                                    TextFieldDefaults.colors(
                                        focusedTextColor = MaterialTheme.colorScheme.onBackground,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        cursorColor = MaterialTheme.colorScheme.onBackground,
                                        selectionColors =
                                            TextSelectionColors(
                                                handleColor = MaterialTheme.colorScheme.onBackground,
                                                backgroundColor = Color.Transparent,
                                            ),
                                    ),
                            )
                        }
                    }

                    Row(
                        modifier =
                            Modifier
                                .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                                .fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier,
                            colors =
                                CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ),
                        ) {
                            TextField(
                                value = valueAmount,
                                modifier =
                                    Modifier
                                        .fillMaxWidth(),
                                placeholder = { Text(text = "Введите сумму") },
                                shape = MaterialTheme.shapes.small.copy(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                onValueChange = {
                                    valueAmount = it
                                },
                                trailingIcon = {},
                                colors =
                                    TextFieldDefaults.colors(
                                        focusedTextColor = MaterialTheme.colorScheme.onBackground,
                                        unfocusedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent,
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        cursorColor = MaterialTheme.colorScheme.onBackground,
                                        selectionColors =
                                            TextSelectionColors(
                                                handleColor = MaterialTheme.colorScheme.onBackground,
                                                backgroundColor = Color.Transparent,
                                            ),
                                    ),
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
                            val label = when {
                                issue != null -> issue.title
                                fee != null -> "${fee.toTokenAmount().toPlainString()} TRX"
                                quote is CommissionUiState.Error -> "Ошибка расчёта"
                                quote == CommissionUiState.Loading -> "Расчёт…"
                                else -> "—"
                            }
                            Text(label, fontWeight = FontWeight.SemiBold)
                        }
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
                                    "Мы взымаем комиссию в TRX, которая рассчитывается исходя из количества полученных AML отчетов и числа оплаченных услуг, " +
                                        "связанных с проверкой по AML. " +
                                        "Размер комиссии напрямую зависит от объема предоставленных отчетов и оплаченных проверок на соответствие требованиям по борьбе с отмыванием денег (AML).",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    Button(
                        enabled = issue == null && fee != null && amount != null && !isConfirmTransaction,
                        onClick = {
                            if (result != null && fee != null && amount != null && viewModel.isValidTronAddress(addressSending)) {
                                setIsConfirmTransaction(true)
                                viewModel.onClickedReject(
                                    toAddress = addressSending,
                                    addressWithTokens = source,
                                    amount = amount.toSunAmount(),
                                    commission = fee,
                                    tokenEntity = tokenEntity,
                                    commissionResult = result,
                                )
                            }
                        },
                        modifier =
                            Modifier
                                .protectFromTapjacking()
                                .padding(vertical = 24.dp, horizontal = 16.dp)
                                .fillMaxWidth()
                                .height(50.dp),
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = issue?.title ?: "Отправить",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    ContentBottomSheetTransferProcessing(onClick = {
                    })
                }
            }
        }
    }
    return isOpenSheet to { setIsOpenSheet(it) }
}
