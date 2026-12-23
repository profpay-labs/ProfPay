package com.profpay.feature.wallet.presentation.systemtrx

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.profpay.core.common.converter.toTokenAmount
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.systemtrx.components.AddressActions
import com.profpay.feature.wallet.presentation.systemtrx.components.ReissueAddressSheet
import com.profpay.feature.wallet.presentation.systemtrx.components.ReserveCard
import com.profpay.feature.wallet.presentation.systemtrx.components.ReserveSectionTitle
import com.profpay.feature.wallet.presentation.systemtrx.components.SystemAddressSheet
import com.profpay.feature.wallet.presentation.systemtrx.components.SystemTrxBackup
import com.profpay.feature.wallet.presentation.systemtrx.components.SystemTrxInfoSheet
import com.profpay.feature.wallet.presentation.systemtrx.components.SystemTrxManagement
import com.profpay.feature.wallet.presentation.systemtrx.components.SystemTrxPurposes
import com.profpay.wallet.presentation.ui.components.custom.CustomBottomCard
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount
import java.math.BigInteger

enum class SystemTrxBackupMode { Available, Missing, KeyUnavailable }

private enum class SystemTrxSheet { Info, Address, Reissue }

@Composable
fun SystemTrxScreen(
    address: String,
    balanceSun: BigInteger?,
    bottomPadding: Dp,
    backupMode: SystemTrxBackupMode?,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onHistory: () -> Unit,
    onReissue: (() -> Unit)?,
    onSaveBackup: () -> Unit,
    onOpenBackup: () -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
    backupEnabled: Boolean = true,
    header: @Composable (actions: @Composable () -> Unit) -> Unit,
) {
    val canReissue = onReissue != null
    // При смене адреса закрываем старый QR-код и подтверждение перевыпуска.
    var sheet by remember(address, canReissue) { mutableStateOf<SystemTrxSheet?>(null) }
    val ready = address.isNotBlank() && balanceSun != null
    val dismiss = { sheet = null }
    val backupActions = backupMode?.let { mode ->
        @Composable {
            SystemTrxBackup(
                mode = mode,
                enabled = backupEnabled,
                onSave = onSaveBackup,
                onOpen = onOpenBackup,
                onCreate = onCreate,
            )
        }
    }

    Column(modifier) {
        header {
            IconButton(onClick = { sheet = SystemTrxSheet.Info }) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.system_trx_info),
                    modifier = Modifier.size(23.dp),
                    tint = Color.White,
                )
            }
        }

        CustomBottomCard(
            bottomPadding = bottomPadding.value,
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
                        primaryLabel = stringResource(R.string.system_trx_qr),
                        primaryIcon = R.drawable.system_trx_qr,
                        onPrimary = { sheet = SystemTrxSheet.Address },
                        onShare = { onShare(address) },
                    )
                } else if (backupActions != null) {
                    backupActions()
                } else {
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally).padding(24.dp))
                }

                ReserveSectionTitle(stringResource(R.string.system_trx_purposes))
                SystemTrxPurposes()

                if (ready) {
                    val requestReissue = if (canReissue) ({ sheet = SystemTrxSheet.Reissue }) else null
                    SystemTrxManagement(onHistory, onReissue = requestReissue)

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
                onReissue?.invoke()
            },
            onDismiss = dismiss,
        )
        null -> Unit
    }
}
