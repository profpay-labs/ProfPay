package com.profpay.domain.aml.usecase

import com.profpay.domain.security.repository.WalletBackgroundAccess
import javax.inject.Inject

class ProcessAutomaticAml @Inject constructor(
    private val access: WalletBackgroundAccess,
    private val queue: Queue,
) {
    fun interface Queue {
        /** Возвращает true, если очереди нужен повторный проход. */
        suspend fun drain(): Boolean
    }

    suspend operator fun invoke(): Boolean = access.canSync() && queue.drain()
}
