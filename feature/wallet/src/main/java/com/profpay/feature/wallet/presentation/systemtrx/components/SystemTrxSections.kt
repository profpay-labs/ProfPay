package com.profpay.feature.wallet.presentation.systemtrx.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.profpay.feature.wallet.R
import com.profpay.feature.wallet.presentation.systemtrx.SystemTrxBackupMode
import com.profpay.wallet.presentation.ui.theme.detail
import com.profpay.wallet.presentation.ui.theme.greenColor
import com.profpay.wallet.presentation.ui.theme.listTitle
import com.profpay.wallet.presentation.ui.theme.sectionTitle
import com.profpay.core.ui.R as UiR

@Composable
internal fun ReserveSectionTitle(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        modifier = modifier.padding(start = 3.dp, top = 3.dp).semantics { heading() },
        style = MaterialTheme.typography.sectionTitle,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
internal fun SystemTrxPurposes(modifier: Modifier = Modifier) {
    ReserveGroup(modifier) {
        ReserveRow(
            title = stringResource(R.string.system_trx_activation),
            description = stringResource(R.string.system_trx_activation_description),
            icon = UiR.drawable.pp_ui_power,
        )

        ReserveDivider()

        ReserveRow(
            title = stringResource(R.string.system_trx_fees),
            description = stringResource(R.string.system_trx_fees_description),
            icon = UiR.drawable.pp_ui_receipt,
            tint = MaterialTheme.colorScheme.greenColor,
        )
    }
}

@Composable
internal fun SystemTrxManagement(onHistory: () -> Unit, onReissue: (() -> Unit)?, modifier: Modifier = Modifier) {
    ReserveGroup(modifier) {
        ReserveRow(
            title = stringResource(R.string.system_trx_history),
            icon = UiR.drawable.pp_ui_history,
            onClick = onHistory,
        )

        if (onReissue != null) {
            ReserveDivider()
            ReserveRow(
                title = stringResource(R.string.system_trx_replace),
                icon = UiR.drawable.pp_ui_refresh,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onReissue,
            )
        }
    }
}

@Composable
internal fun SystemTrxBackup(
    mode: SystemTrxBackupMode,
    enabled: Boolean,
    onSave: () -> Unit,
    onOpen: () -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmCreation by remember(mode) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ReserveSectionTitle(stringResource(R.string.system_trx_backup))

        ReserveGroup(Modifier) {
            if (mode == SystemTrxBackupMode.Available) {
                ReserveRow(
                    title = stringResource(R.string.system_trx_save),
                    description = stringResource(R.string.system_trx_encrypted_file),
                    icon = UiR.drawable.pp_ui_download,
                    enabled = enabled,
                    onClick = onSave,
                )

                ReserveDivider()

                ReserveRow(
                    title = stringResource(R.string.system_trx_verify),
                    description = stringResource(R.string.system_trx_verify_description),
                    icon = UiR.drawable.pp_ui_check,
                    tint = colors.greenColor,
                    enabled = enabled,
                    onClick = onOpen,
                )
            } else {
                if (mode == SystemTrxBackupMode.KeyUnavailable) {
                    ReserveRow(
                        title = stringResource(R.string.system_trx_key_unavailable),
                        description = stringResource(R.string.system_trx_key_unavailable_description),
                        icon = UiR.drawable.pp_ui_error_mark,
                        tint = colors.error,
                    )

                    ReserveDivider()
                }

                ReserveRow(
                    title = stringResource(R.string.system_trx_restore),
                    description = stringResource(R.string.system_trx_encrypted_backup),
                    icon = UiR.drawable.pp_ui_key,
                    enabled = enabled,
                    onClick = onOpen,
                )

                if (mode == SystemTrxBackupMode.Missing) {
                    ReserveDivider()
                    ReserveRow(
                        title = stringResource(R.string.system_trx_add_address),
                        description = stringResource(R.string.system_trx_add_address_description),
                        icon = UiR.drawable.pp_ui_plus,
                        tint = colors.onSurfaceVariant,
                        enabled = enabled,
                        onClick = { confirmCreation = true },
                    )
                }
            }

            BackupHint()
        }
    }

    if (confirmCreation) {
        CreateSystemAddressSheet(
            onConfirm = {
                confirmCreation = false

                if (enabled) onCreate()
            },
            onDismiss = { confirmCreation = false },
        )
    }
}

@Composable
private fun BackupHint() {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp)
            .background(colors.primary.copy(alpha = 0.07f), RoundedCornerShape(15.dp))
            .padding(horizontal = 13.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            painterResource(UiR.drawable.pp_ui_shield),
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = colors.primary,
        )

        Text(
            text = stringResource(R.string.system_trx_backup_hint),
            style = MaterialTheme.typography.detail,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReserveGroup(modifier: Modifier, content: @Composable () -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(23.dp)) {
        Column { content() }
    }
}

@Composable
private fun ReserveDivider() {
    HorizontalDivider(Modifier.padding(start = 67.dp, end = 17.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ReserveRow(
    title: String,
    @DrawableRes icon: Int,
    description: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val action = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(action)
            .alpha(if (enabled) 1f else 0.5f)
            .heightIn(min = if (description == null) 61.dp else 69.dp)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(39.dp).background(tint.copy(alpha = 0.1f), RoundedCornerShape(14.dp)).padding(9.dp),
            tint = tint,
        )

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.listTitle)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.detail, color = colors.onSurfaceVariant)
            }
        }

        if (onClick != null) {
            Icon(painterResource(UiR.drawable.pp_ui_right), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
        }
    }
}
