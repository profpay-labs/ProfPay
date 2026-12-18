package com.profpay.wallet.presentation.ui.feature.smartList.bottomSheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.domain.contract.model.Deal
import com.profpay.domain.contract.model.DealParticipant
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SheetSuccessCapsule
import com.profpay.wallet.presentation.ui.feature.smartList.smartCard.DealAddress
import com.profpay.wallet.presentation.ui.feature.smartList.smartCard.DealField
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import com.profpay.wallet.presentation.viewmodel.smartcontract.usecases.isAddressZero

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DealDetailsSheet(deal: Deal, onCopy: (String) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Детали сделки", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onDismiss) {
                Icon(painterResource(R.drawable.pp_close), "Закрыть детали", Modifier.size(22.dp))
            }
        }

        SheetSuccessCapsule(Modifier.align(Alignment.CenterHorizontally))

        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    DealAddress("Адрес контракта", deal.contractAddress, onCopy)
                    DealField("Сумма", deal.amount.inUsdt())
                    DealField("Общая комиссия", deal.blockchainData?.totalExpertCommissions?.inUsdt() ?: "—")

                    val dispute = deal.disputeStatus
                    if (dispute != null && dispute.decisionAdmin.isNotBlank() && !isAddressZero(dispute.decisionAdmin)) {
                        DealField("Сумма покупателю", dispute.amountToBuyer.inUsdt())
                        DealField("Сумма продавцу", dispute.amountToSeller.inUsdt())
                    }
                }
            }

            ParticipantDetails("Получатель", deal.seller, onCopy)
            ParticipantDetails("Отправитель", deal.buyer, onCopy)
        }
    }
}

@Composable
private fun ParticipantDetails(title: String, participant: DealParticipant, onCopy: (String) -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 10.dp),
    )

    Surface(shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            DealAddress("Адрес", participant.walletAddress, onCopy)

            val username = participant.username
            val display = if (username.isBlank()) "—" else "@${username.removePrefix("@")}"
            DealField("Telegram", username, onCopy, display)
            DealField("Telegram ID", participant.telegramId.toString(), onCopy)
        }
    }
}

private fun Long.inUsdt(): String = "${toBigInteger().toTokenAmount().tokenAmount()} USDT"
