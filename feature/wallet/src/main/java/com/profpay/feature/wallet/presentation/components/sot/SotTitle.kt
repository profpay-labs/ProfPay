package com.profpay.feature.wallet.presentation.components.sot

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.R

val WalletAddressLocal.isMainSot: Boolean
    get() = isGeneralAddress || sotIndex.toInt() == 0 || sotDerivationIndex == 0

@Composable
fun WalletAddressLocal.sotTitle(): String = stringResource(sotTitleId, (sotIndex + 1).toString())

fun WalletAddressLocal.sotTitle(resources: Resources): String =
    resources.getString(sotTitleId, (sotIndex + 1).toString())

private val WalletAddressLocal.sotTitleId: Int
    get() = when {
        sotIndex.toInt() !in 0..6 -> R.string.wallet_sot_archived
        isMainSot -> R.string.wallet_sot_main
        else -> R.string.wallet_sot_number
    }
