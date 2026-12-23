package com.profpay.feature.settings.presentation.backups.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.feature.settings.R

@Composable
internal fun walletCount(count: Int): String = stringResource(
    countLabel(count, R.string.backup_wallet_one, R.string.backup_wallet_few, R.string.backup_wallet_many),
    count,
)

@Composable
internal fun addressCount(count: Int): String = stringResource(
    countLabel(count, R.string.backup_address_one, R.string.backup_address_few, R.string.backup_address_many),
    count,
)

@StringRes
private fun countLabel(count: Int, @StringRes one: Int, @StringRes few: Int, @StringRes many: Int): Int = when {
    count % 100 in 11..14 -> many
    count % 10 == 1 -> one
    count % 10 in 2..4 -> few
    else -> many
}
