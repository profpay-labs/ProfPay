package com.profpay.feature.wallet.presentation.components.share

import android.content.Intent

fun receiveShareIntent(address: String, tokenName: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Пополнение кошелька")
        putExtra(
            Intent.EXTRA_TEXT,
            "Мой публичный адрес для получения $tokenName:\n$address\n\n" +
                "Данное сообщение отправлено с помощью приложения ProfPay Wallet",
        )
    }
