package com.profpay.core.network.auth

import java.io.IOException

/** Привязка одного запроса к кошельку и сессии, в которой пользователь его начал. */
class WalletRequestAuthorization(val address: String, val isCurrent: () -> Boolean)

/** Запрос был отклонён до передачи в сетевой слой. */
class WalletRequestAuthorizationRejected(
    message: String = "Wallet request authorization expired",
    cause: Throwable? = null,
) : IOException(message, cause)
