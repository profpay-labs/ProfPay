package com.profpay.wallet.notification

import com.profpay.core.common.converter.toTokenAmount
import com.profpay.core.database.entities.wallet.IncomingPush
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.wallet.presentation.ui.shared.utils.tokenAmount

internal data class WalletNotice(
    val key: String,
    val title: String,
    val text: String,
    val kind: NoticeKind,
    val transfer: NotificationTransferHint? = null,
)

private fun String.shortAddress(): String = if (length > 12) take(6) + "…" + takeLast(4) else this

internal fun IncomingPush.incomeNotice(eventKey: String): WalletNotice {
    val value = amount.toBigInteger().toTokenAmount().tokenAmount()
    val source = if (walletId == 0L) "Системный адрес · от" else "Отправитель ·"

    return WalletNotice(
        "$txId:$eventKey",
        "Получено $value $token",
        "$source ${sender.shortAddress()}",
        NoticeKind.Income,
        NotificationTransferHint(walletId = walletId, recipient = recipient, token = token),
    )
}

internal fun PushEvent.TransferSuccess.notice(): WalletNotice {
    val symbol = transactionType.tokenSymbol()

    val title = if (symbol != null && amount > 0) {
        "Отправлено ${amount.toBigInteger().toTokenAmount().tokenAmount()} $symbol"
    } else {
        "Перевод подтверждён"
    }

    val text = if (recipient.isNullOrBlank()) {
        "Сеть TRON подтвердила перевод."
    } else {
        "Получатель · ${recipient.shortAddress()}"
    }

    return WalletNotice(
        "transfer-ok:$txid",
        title,
        text,
        NoticeKind.Transfer,
        NotificationTransferHint(
            sender = senderAddress.takeIf(String::isNotBlank),
            recipient = recipient?.takeIf(String::isNotBlank),
            token = symbol,
            amount = amount.takeIf { it > 0 }?.toString(),
        ),
    )
}

internal fun PushEvent.TransferError.notice() = WalletNotice(
    "transfer-error:$transactionId",
    "Перевод не подтверждён",
    "Перед повторной отправкой проверьте статус перевода в истории.",
    NoticeKind.Attention,
    NotificationTransferHint(
        sender = senderAddress.takeIf(String::isNotBlank),
        token = transactionType.tokenSymbol(),
        amount = amount.takeIf { it > 0 }?.toString(),
    ),
)

private fun String.tokenSymbol(): String? = when (this) {
    "USDT_TRC20", "USDT" -> "USDT"
    "TRX" -> "TRX"
    else -> null
}

internal fun PushEvent.AmlPaymentSuccess.notice() = WalletNotice(
    if (address != null) "aml-ok:$transactionId:$address:$token" else "aml-ok:$transactionId",
    "Отчёт AML готов",
    "Откройте перевод, чтобы посмотреть оценку риска и скачать PDF.",
    NoticeKind.Aml,
    address?.let { NotificationTransferHint(recipient = it, token = token) },
)

internal fun PushEvent.AmlPaymentError.notice() = WalletNotice(
    "aml-error:$transactionId",
    "Оплата AML не подтверждена",
    "Проверьте статус в деталях перевода перед повторной оплатой.",
    NoticeKind.Attention,
)

internal fun PushEvent.DeployContractSuccess.notice() = WalletNotice(
    "contract:$contractAddress",
    "Смарт-контракт создан",
    "Адрес контракта · ${contractAddress.shortAddress()}",
    NoticeKind.Smart,
)

internal fun PushEvent.OperationError.notice(): WalletNotice {
    val (title, text) = when {
        commission -> "Комиссия не подтверждена" to "Проверьте статус операции. Не отправляйте платёж повторно."
        type == "AML_CHECK" && amlStatus == "REPORT_DELAYED" ->
            "Отчёт AML задерживается" to "Оплата принята. Дождитесь обновления статуса в деталях перевода."
        type == "AML_CHECK" && amlStatus == "PAYMENT_UNCONFIRMED" ->
            "Оплата AML не подтверждена" to "Проверьте статус в деталях перевода перед повторной оплатой."
        type == "AML_CHECK" -> "Проверка AML не завершена" to "Проверьте статус отчёта в деталях перевода."
        type == "CONTRACT_DEPLOY" -> "Контракт не создан" to "Проверьте состояние контракта и баланс TRX."
        type == "CONTRACT_CALL" -> "Сделка не обновлена" to "Проверьте текущий статус в разделе «Смарт»."
        else -> "Перевод не подтверждён" to "Проверьте статус в истории перед повторной отправкой."
    }

    return WalletNotice("operation:$type:$id:${txId.orEmpty()}", title, text, NoticeKind.Attention)
}

internal fun PushEvent.DealUpdate.notice(): WalletNotice {
    val text = when (status) {
        "CREATED" -> "Проверьте условия новой сделки в разделе «Смарт»."
        "BUYER_CREATED" -> "Покупатель создал сделку. Проверьте сумму и условия."
        "BUYER_DEPOSITED" -> "Покупатель внёс депозит."
        "BUYER_CONFIRMED" -> "Покупатель подтвердил выполнение условий сделки."
        "SELLER_CONFIRMED" -> "Продавец подтвердил выполнение условий сделки."
        "SELLER_PAID_EXPERT_FEE" -> "Продавец оплатил работу эксперта."
        "BUYER_OPEN_DISPUTE" -> "Покупатель открыл спор."
        "SELLER_OPEN_DISPUTE" -> "Продавец открыл спор."
        "EXPERT_SET_DECISION" -> "Эксперт предложил решение по спору."
        "EXPERT_DISPUTE_AGREED" -> "Эксперт поддержал решение по спору."
        "EXPERT_DISPUTE_DECLINE" -> "Эксперт отклонил решение по спору."
        "BUYER_DISPUTE_AGREED" -> "Покупатель принял решение по спору."
        "BUYER_DISPUTE_DECLINE" -> "Покупатель отклонил решение по спору."
        "SELLER_DISPUTE_AGREED" -> "Продавец принял решение по спору."
        "SELLER_DISPUTE_DECLINE" -> "Продавец отклонил решение по спору."
        "BUYER_CANCEL_CONTRACT", "BUYER_CANCEL_PAID_CONTRACT", "BUYER_CANCEL_DEAL" -> "Покупатель отменил сделку."
        "SELLER_CANCEL_CONTRACT", "SELLER_CANCEL_DEAL" -> "Продавец отменил сделку."
        "BUYER_DELETE_CONTRACT" -> "Покупатель удалил контракт."
        else -> "Статус сделки изменился. Откройте её, чтобы посмотреть подробности."
    }

    val dispute = "DISPUTE" in status || status == "EXPERT_SET_DECISION"
    val title = if (dispute) "Спор по сделке №$id" else "Сделка №$id"

    return WalletNotice("deal:$id:${notificationId ?: status}", title, text, NoticeKind.Smart)
}
