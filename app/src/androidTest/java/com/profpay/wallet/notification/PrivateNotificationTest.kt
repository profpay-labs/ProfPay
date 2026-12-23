package com.profpay.wallet.notification

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.UUID

class PrivateNotificationTest {
    @Test
    fun incomingAndOutgoingLookIdenticalWithTwoPins() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(app.cacheDir, UUID.randomUUID().toString())
        val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir(): File = directory
        }

        val manager = app.getSystemService(NotificationManager::class.java)
        val marker = File(directory, "private_login")
        check(directory.mkdir())

        try {
            check(marker.createNewFile())
            val incoming = post(context, manager, NoticeKind.Income, "Получено 2 TRX")
            val outgoing = post(context, manager, NoticeKind.Transfer, "Отправлено 5 USDT")

            val security = post(context, manager, NoticeKind.Security, "Новый вход в кошелёк")
            assertEquals("PROFPAY_SECURITY", security.channelId)

            for (notice in listOf(incoming, outgoing, security)) {
                assertEquals("Новое событие", notice.extras.getString(Notification.EXTRA_TITLE))
                assertEquals("Откройте ProfPay, чтобы узнать подробности.", notice.extras.getString(Notification.EXTRA_TEXT))
                assertNull(notice.extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
                assertNull(notice.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
                assertEquals(Notification.VISIBILITY_SECRET, notice.visibility)
                assertNotNull(notice.contentIntent)
            }
            assertEquals(incoming.color, outgoing.color)

            var resets = 0
            EmergencyNotificationPrivacy.resume(context) {
                assertTrue(marker.isFile)
                resets++
            }
            EmergencyNotificationPrivacy.resume(context) { resets++ }
            assertEquals(1, resets)
            assertFalse(marker.exists())

            val regular = post(context, manager, NoticeKind.Transfer, "Отправлено 5 USDT")
            assertEquals("Отправлено 5 USDT", regular.extras.getString(Notification.EXTRA_TITLE))

            EmergencyNotificationPrivacy.suppress(context)
            val privateAgain = post(context, manager, NoticeKind.Transfer, "Отправлено 5 USDT")
            assertEquals("Новое событие", privateAgain.extras.getString(Notification.EXTRA_TITLE))
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun post(context: Context, manager: NotificationManager, kind: NoticeKind, title: String): Notification {
        val previous = manager.activeNotifications.mapTo(mutableSetOf()) { it.key }
        NotificationUtils.showNotification(context, title, "Тестовый адрес", kind, UUID.randomUUID().toString())

        val deadline = SystemClock.elapsedRealtime() + 2_000L
        do {
            val posted = manager.activeNotifications.firstOrNull {
                it.key !in previous && it.id == 0 && it.tag != null
            }
            if (posted != null) {
                manager.cancel(posted.tag, posted.id)
                return posted.notification
            }

            SystemClock.sleep(50)
        } while (SystemClock.elapsedRealtime() < deadline)

        error("Android не опубликовал уведомление")
    }
}
