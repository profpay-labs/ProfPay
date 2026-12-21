package com.profpay.wallet.presentation.ui.feature.wallet.walletSystemTRX

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.components.custom.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.CustomTopAppBar
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.feature.wallet.ReissueAddressSheet
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import java.math.BigInteger

private enum class SystemTrxSheet { Info, Address, Reissue }

@Composable
internal fun SystemTrxContent(
    address: String,
    balanceSun: BigInteger?,
    onBack: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onHistory: () -> Unit,
    onReissue: () -> Unit,
    modifier: Modifier = Modifier,
    messages: WalletMessages? = null,
    backupActions: (@Composable () -> Unit)? = null,
    canReissue: Boolean = true,
) {
    // При смене адреса закрываем старый QR-код и подтверждение перевыпуска.
    var sheet by remember(address, canReissue) { mutableStateOf<SystemTrxSheet?>(null) }
    val ready = address.isNotBlank() && balanceSun != null
    val dismiss = { sheet = null }

    CustomScaffoldWallet(modifier, messages = messages) { bottom ->
        CustomTopAppBar(title = "Системный TRX", goToBack = onBack) {
            IconButton(onClick = { sheet = SystemTrxSheet.Info }) {
                Icon(Icons.Outlined.Info, "О системном TRX", Modifier.size(23.dp), tint = Color.White)
            }
        }

        CustomBottomCard(
            bottomPadding = bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifierColumn = Modifier.verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(17.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (ready) {
                    ReserveCard(
                        address = address,
                        balance = balanceSun.toTokenAmount().tokenAmount(),
                        onCopy = { onCopy(address) },
                    )
                    AddressActions(
                        primaryLabel = "QR-код",
                        primaryIcon = R.drawable.pp_qr_code,
                        onPrimary = { sheet = SystemTrxSheet.Address },
                        onShare = { onShare(address) },
                    )
                } else if (backupActions != null) {
                    backupActions()
                } else {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                }

                ReserveSectionTitle("На что идут TRX")
                SystemTrxPurposes()

                if (ready) {
                    val reissue = if (canReissue) ({ sheet = SystemTrxSheet.Reissue }) else null
                    SystemTrxManagement(onHistory, onReissue = reissue)
                    backupActions?.invoke()
                }
            }
        }
    }

    when (sheet) {
        SystemTrxSheet.Info -> SystemTrxInfoSheet(onDismiss = dismiss)
        SystemTrxSheet.Address -> SystemAddressSheet(
            address = address,
            onCopy = {
                dismiss()
                onCopy(address)
            },
            onShare = {
                dismiss()
                onShare(address)
            },
            onDismiss = dismiss,
        )
        SystemTrxSheet.Reissue -> ReissueAddressSheet(
            onConfirm = {
                dismiss()
                onReissue()
            },
            onDismiss = dismiss,
        )
        null -> Unit
    }
}
