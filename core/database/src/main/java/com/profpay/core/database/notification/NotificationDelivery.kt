package com.profpay.core.database.notification

import com.profpay.core.database.AppDatabase
import com.profpay.core.database.entities.wallet.NotificationTransferHint
import com.profpay.core.database.entities.wallet.ShownNotification
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class NotificationDelivery @Inject constructor(
    private val database: AppDatabase,
) {
    private val delivery = Mutex()

    suspend fun postOnce(
        key: String,
        transfer: NotificationTransferHint?,
        post: (deliveryId: String) -> Boolean,
    ) = delivery.withLock {
        val dao = database.getWalletSyncDao()
        val proposed = ShownNotification(key, transfer, pendingDeliveryId = UUID.randomUUID().toString())

        // Если процесс остановится до подтверждения доставки, повтор обновит уведомление с тем же тегом.
        val id = if (dao.claim(proposed) != -1L) {
            proposed.pendingDeliveryId
        } else {
            dao.shownNotification(key)?.pendingDeliveryId
        } ?: return@withLock

        if (post(id)) {
            dao.acknowledgeNotification(key)
        } else {
            dao.release(key)
        }
    }
}
