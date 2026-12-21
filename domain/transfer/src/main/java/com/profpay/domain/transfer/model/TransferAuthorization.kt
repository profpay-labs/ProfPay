package com.profpay.domain.transfer.model

/** Разрешение на отправку из того же кошелька и сессии, в которой пользователь видел подтверждение. */
class TransferAuthorization(val walletId: Long, val isCurrent: () -> Boolean)
