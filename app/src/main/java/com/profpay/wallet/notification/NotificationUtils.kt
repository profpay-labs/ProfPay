package com.profpay.wallet.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.profpay.core.common.WalletSpace
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.wallet.MainActivity
import com.profpay.wallet.R
import java.util.UUID

enum class NoticeKind(val label: String, val accent: Int) {
    Security("Безопасность", 0xFF2858E5.toInt()),
    Income("Поступление", 0xFF008565.toInt()),
    Transfer("Перевод", 0xFF2858E5.toInt()),
    Aml("Проверка AML", 0xFF3159D8.toInt()),
    Smart("Смарт-контракты", 0xFF7351C9.toInt()),
    Attention("Требует внимания", 0xFFC24326.toInt()),
    Wallet("Кошелёк", 0xFF2858E5.toInt()),
}

object NotificationUtils {
    private const val SECURITY = "PROFPAY_SECURITY"
    private const val EVENTS = "PROFPAY_TRANSACTION_NOTIFICATIONS"

    // Сохраняем ID канала Pushy 1.0.127 и выбор пользователя после обновления.
    private const val SERVICE = "pushy_foreground_service_2"
    internal const val OPEN_EVENT = "com.profpay.wallet.OPEN_EVENT"
    internal const val OPEN_PRIVATE_EVENT = "com.profpay.wallet.OPEN_PRIVATE_EVENT"
    internal const val EVENT_KEY = "event_key"

    fun areNotificationsEnabled(context: Context): Boolean = enabled(context, EVENTS)

    fun securityEnabled(context: Context): Boolean = enabled(context, SECURITY)

    fun securitySettings(context: Context): Intent {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) {
            return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }

        return Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, SECURITY)
    }

    private fun securityChannel() =
        NotificationChannel(SECURITY, "Безопасность", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Новые входы в кошелёк на других устройствах"
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

    fun serviceVisible(context: Context): Boolean = enabled(context, SERVICE)

    private fun enabled(context: Context, id: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)

        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(id)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun serviceSettings(context: Context): Intent =
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, SERVICE)

    fun foregroundNotification(context: Context): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        val service = NotificationChannel(SERVICE, "Фоновая доставка", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Служебное уведомление. Его можно скрыть, сообщения о кошельке продолжат приходить."
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        }
        val events = NotificationChannel(EVENTS, "Операции кошелька", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Переводы, отчёты AML и сделки"
        }
        manager.createNotificationChannels(listOf(service, events, securityChannel()))

        val settings = PendingIntent.getActivity(
            context,
            1,
            serviceSettings(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(context, SERVICE)
            .setSmallIcon(R.drawable.pp_notification)
            .setColor(NoticeKind.Wallet.accent)
            .setContentTitle("Фоновая доставка уведомлений")
            .setContentText("Нажмите и отключите канал «Фоновая доставка»")
            .setContentIntent(settings)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setShowWhen(false)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setLocalOnly(true)
            .build()
    }

    fun showNotification(
        context: Context,
        title: String,
        text: String,
        kind: NoticeKind = NoticeKind.Wallet,
        notificationKey: String? = null,
        deliveryId: String? = null,
    ): Boolean = synchronized(EmergencyNotificationPrivacy) {
        // Включение второго PIN удаляет старые уведомления под той же блокировкой.
        if (WalletSpace.current != WalletSpace.Primary) return false

        val manager = context.getSystemService(NotificationManager::class.java)
        val security = kind == NoticeKind.Security
        val channel = if (security) SECURITY else EVENTS
        if (security) manager.createNotificationChannel(securityChannel())
        if (!enabled(context, channel)) return false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }

        val privateMode = EmergencyPrivacy.active(context)
        if (privateMode && notificationKey == null) return false

        val identity = deliveryId ?: UUID.randomUUID().toString()
        val pending = openEventIntent(context, identity, notificationKey, privateMode)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.pp_notification)
            .setContentIntent(pending)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setNoticeContent(privateMode, kind, title, text)
            .build()

        manager.notify(identity, 0, notification)

        true
    }

    private fun openEventIntent(
        context: Context,
        identity: String,
        notificationKey: String?,
        privateMode: Boolean,
    ): PendingIntent {
        val open = Intent(context, MainActivity::class.java).apply {
            // Extras не участвуют в сравнении PendingIntent. Не кладём хеши или адреса в URI.
            identifier = identity
            action = if (privateMode) OPEN_PRIVATE_EVENT else OPEN_EVENT
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EVENT_KEY, notificationKey)
        }
        return PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
    }

    private fun NotificationCompat.Builder.setNoticeContent(
        privateMode: Boolean,
        kind: NoticeKind,
        title: String,
        text: String,
    ): NotificationCompat.Builder {
        if (privateMode) {
            return setContentTitle("Новое событие")
                .setContentText("Откройте ProfPay, чтобы узнать подробности.")
                .setColor(NoticeKind.Wallet.accent)
                .setLocalOnly(true)
        }

        return setContentTitle(title)
            .setContentText(text)
            .setColor(kind.accent)
            .setSubText(kind.label)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
    }
}
