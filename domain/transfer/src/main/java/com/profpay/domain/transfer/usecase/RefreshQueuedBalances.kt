package com.profpay.domain.transfer.usecase

import com.profpay.domain.security.repository.WalletBackgroundAccess
import javax.inject.Inject

class RefreshQueuedBalances @Inject constructor(
    private val access: WalletBackgroundAccess,
    private val queue: Queue,
) {
    fun interface Queue {
        /** Возвращает true, если очереди нужен повторный проход. */
        suspend fun drain(): Boolean
    }

    suspend operator fun invoke(): Boolean = access.canSync() && queue.drain()
}
