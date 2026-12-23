package com.profpay.feature.home.presentation.components

import com.profpay.domain.wallet.model.TokenType
import com.profpay.core.ui.R as UiR

internal val TokenType.homeIcon: Int
    get() = when (this) {
        TokenType.TRX -> UiR.drawable.pp_ui_trx_tron
        TokenType.USDT -> UiR.drawable.pp_ui_usdt_tron
    }
