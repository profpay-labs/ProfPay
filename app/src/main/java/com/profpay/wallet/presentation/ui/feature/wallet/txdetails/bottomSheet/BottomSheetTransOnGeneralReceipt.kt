package com.profpay.wallet.presentation.ui.feature.wallet.txdetails.bottomSheet

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.connection.title
import com.profpay.wallet.presentation.ui.extensions.protectFromTapjacking
import com.profpay.wallet.presentation.ui.feature.wallet.txdetails.TransactionSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletSots.sotTitle
import com.profpay.wallet.presentation.ui.shared.utils.feeAmount
import com.profpay.wallet.presentation.viewmodel.dto.transfer.CommissionUiState
import com.profpay.wallet.presentation.viewmodel.dto.transfer.TransferUiEvent
import com.profpay.wallet.presentation.viewmodel.wallet.walletSot.GeneralTransactionViewModel
import java.math.BigInteger

@Composable
internal fun BottomSheetTransOnGeneralReceipt(
    addressWithTokens: AddressWithTokensLocal,
    transaction: TransactionSummary,
    messages: WalletMessages,
    onDismiss: () -> Unit,
    viewModel: GeneralTransactionViewModel = hiltViewModel(),
) {
    val token = addressWithTokens.tokens.firstOrNull { it.tokenName == transaction.tokenName }
    val issue = LocalConnection.current.issue
    val activationFee by viewModel.generalAddressActivatedCommission.collectAsStateWithLifecycle()
    val event by viewModel.uiEventTransfer.collectAsStateWithLifecycle()
    var quote by remember(transaction.transactionId, token?.tokenId) {
        mutableStateOf<CommissionUiState>(CommissionUiState.Loading)
    }

    // Расчёт относится только к выбранному поступлению. Закрытие формы отменяет ожидание расчёта.
    LaunchedEffect(transaction.transactionId, token?.tokenId, issue) {
        if (event != TransferUiEvent.Idle) return@LaunchedEffect

        quote = CommissionUiState.Loading
        quote = when {
            issue != null -> CommissionUiState.Error(issue.title)
            token == null -> CommissionUiState.Error("Баланс актива недоступен")
            else -> viewModel.prepareTransaction(addressWithTokens, transaction.amount, transaction.tokenName)
        }
    }

    LaunchedEffect(event) {
        when (val result = event) {
            is TransferUiEvent.Success -> messages.success("Перевод на главную соту подтверждён")
            is TransferUiEvent.Pending -> messages.notices.showInfoSnackbar("Статус перевода", result.message, "Закрыть")
            is TransferUiEvent.Error -> messages.critical("Перевод валюты невозможен", result.message)
            TransferUiEvent.Idle, TransferUiEvent.Loading -> return@LaunchedEffect
        }

        viewModel.consumeTransferEvent()
        onDismiss()
    }

    GeneralReceiptConfirmation(
        transaction = transaction,
        source = addressWithTokens.address.sotTitle,
        quote = quote,
        activationFee = activationFee,
        sending = event == TransferUiEvent.Loading,
        onDismiss = onDismiss,
        onConfirm = { result, fee ->
            viewModel.onConfirmTransaction(
                addressWithTokens = addressWithTokens,
                commission = fee,
                tokenEntity = token,
                amount = transaction.amount,
                commissionResult = result,
                sourceTransactionId = transaction.transactionId,
                expectedReceived = amountToReceive(transaction, fee, activationFee),
            )
        },
    )
}

@Composable
internal fun GeneralReceiptConfirmation(
    transaction: TransactionSummary,
    source: String,
    quote: CommissionUiState,
    activationFee: BigInteger?,
    sending: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (EstimateCommissionResult, BigInteger) -> Unit,
) {
    val styles = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val result = quote.resultOrNull
    val fee = result?.commission?.toBigIntegerOrNull()?.takeIf { it.signum() > 0 }
    val received = fee?.let { amountToReceive(transaction, it, activationFee) }
    val validAmount = received != null && received.signum() > 0

    TransactionSheet(title = "На главную соту", onDismiss = { if (!sending) onDismiss() }) {
        Text("${transaction.amount.toTokenAmount().feeAmount()} ${transaction.tokenName}", style = styles.headlineLarge)
        Text("$source → Главная сота", style = styles.bodyMedium, color = colors.onSurfaceVariant)

        when {
            quote is CommissionUiState.Error -> Text(quote.message, color = colors.error)
            result == null -> Text("Расчёт комиссии…", style = styles.bodyMedium)
            fee == null -> Text("Не удалось определить комиссию", color = colors.error)
            else -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        if (transaction.tokenName == "USDT") "Комиссия с Системного TRX" else "Комиссия",
                        style = styles.bodyMedium,
                    )
                    Text("${fee.toTokenAmount().feeAmount()} TRX", style = styles.bodySmall)
                }
                if (activationFee != null) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Активация адреса", style = styles.bodyMedium)
                        Text("${activationFee.toTokenAmount().feeAmount()} TRX", style = styles.bodySmall)
                    }
                }
            }
        }

        if (validAmount) {
            Text("К зачислению ${received.toTokenAmount().feeAmount()} ${transaction.tokenName}", style = styles.bodyMedium)
        } else if (fee != null) {
            Text("Сумма к зачислению должна быть больше нуля", color = colors.error)
        }

        Button(
            enabled = result != null && fee != null && validAmount && !sending && LocalConnection.current.issue == null,
            onClick = { if (result != null && fee != null) onConfirm(result, fee) },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 50.dp).protectFromTapjacking(),
        ) {
            Text(if (sending) "Перевод обрабатывается" else "Подтвердить", style = styles.titleSmall)
        }
    }
}

private fun amountToReceive(
    transaction: TransactionSummary,
    commission: BigInteger,
    activationFee: BigInteger?,
): BigInteger = if (transaction.tokenName == "TRX") {
    transaction.amount - commission - (activationFee ?: BigInteger.ZERO)
} else {
    transaction.amount
}
