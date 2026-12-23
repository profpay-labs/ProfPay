package com.profpay.wallet.notification

import android.content.Context
import com.profpay.data.aml.service.AutomaticAmlNotice
import com.profpay.data.aml.service.AutomaticAmlQueue
import com.profpay.data.transfer.service.IncomingPushQueue
import com.profpay.data.transfer.service.IncomingTransferNotice
import com.profpay.wallet.workers.AutomaticAmlScheduler
import com.profpay.wallet.workers.BalanceRefreshScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

internal class WalletQueueNotifications @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val aml: AutomaticAmlScheduler,
    private val balances: BalanceRefreshScheduler,
) : IncomingPushQueue.Effects, AutomaticAmlQueue.Notifications {
    override fun scheduleAutomaticAml() = aml.request()

    override fun scheduleBalanceRefresh() = balances.request()

    override fun showNotice(notice: IncomingTransferNotice, deliveryId: String): Boolean =
        show(notice.incomeNotice(), deliveryId)

    override fun show(notice: AutomaticAmlNotice, deliveryId: String): Boolean {
        val message = if (notice.ready) {
            PushEvent.AmlPaymentSuccess(notice.txId, notice.address, notice.token).notice()
        } else {
            WalletNotice(
                notice.key,
                "Автопроверка AML не завершена",
                "Проверьте статус в деталях перевода, прежде чем оплачивать отчёт.",
                NoticeKind.Attention,
            )
        }

        return show(message, deliveryId)
    }

    private fun show(notice: WalletNotice, deliveryId: String): Boolean =
        NotificationUtils.showNotification(context, notice.title, notice.text, notice.kind, notice.key, deliveryId)
}
