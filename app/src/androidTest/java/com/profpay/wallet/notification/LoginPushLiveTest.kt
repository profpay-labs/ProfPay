package com.profpay.wallet.notification

import android.app.Notification
import android.app.NotificationManager
import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.profpay.core.crypto.EcdsaSigner
import com.profpay.core.security.privacy.EmergencyPrivacy
import com.profpay.core.tron.impl.AddressUtilitiesImpl
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import me.pushy.sdk.Pushy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Только явный ручной прогон. Создаёт отдельный профиль без средств и отправляет один push. */
class LoginPushLiveTest {
    @Test
    fun newInstallationArrivesThroughPushy() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveLoginPush") == "true")

        val context = instrumentation.targetContext
        assertFalse("Нужна отдельная тестовая установка без второго PIN", EmergencyPrivacy.active(context))
        val manager = context.getSystemService(NotificationManager::class.java)
        val before = manager.activeNotifications.mapTo(mutableSetOf()) { it.key }
        val token = Pushy.register(context)
        Pushy.listen(context)

        val key = AddressUtilitiesImpl().generateSingleAddress()
        val address = key.address
        val firstApp = UUID.randomUUID().toString()
        val secondApp = UUID.randomUUID().toString()
        val evidence = File(context.filesDir, "login-push-evidence.json")
        val facts = JSONObject().put("root", address).put("firstApp", firstApp).put("secondApp", secondApp)
        evidence.writeText(facts.toString())

        fun post(path: String, data: JSONObject, authenticated: Boolean = false): JSONObject {
            val body = data.toString()
            val request = Request.Builder()
                .url("https://api.profpay-services.com/api/v1/" + path)
                .post(body.toRequestBody("application/json".toMediaType()))

            if (authenticated) {
                val timestamp = (System.currentTimeMillis() / 1000).toString()
                val payload = "POST\n/api/v1/$path\n$timestamp\n" + hash(body)
                request.header("X-Wallet-Address", address)
                request.header("X-Wallet-Public-Key", key.publicKey)
                request.header("X-Wallet-Timestamp", timestamp)
                request.header("X-Wallet-Signature", EcdsaSigner.sign(payload.toByteArray(), key.privateKey).toHex())
            }

            client.newCall(request.build()).execute().use { response ->
                check(response.code == 200) { "Endpoint $path returned HTTP ${response.code}" }

                return JSONObject(checkNotNull(response.body).string())
            }
        }

        fun enroll(appId: String, credential: String): JSONObject {
            val general = JSONObject().put("address", address).put("pubKey", key.publicKey)
            val wallet = JSONObject().put("general", general).put("sots", JSONArray())
            val profile = JSONObject()
                .put("appId", appId)
                .put("deviceToken", credential)
                .put("deviceModel", "Codex Pushy test")
                .put("enrollment", true)
                .put("consentAccepted", true)
                .put("wallets", JSONArray().put(wallet))
                .toString()

            val challenge = post("users/profile-restore/challenge", JSONObject().put("address", address))
            val id = challenge.getString("id")
            val message = "ProfPay profile restore v1\n$id\n${challenge.getString("nonce")}\n" + hash(profile)
            val signature = EcdsaSigner.sign(message.toByteArray(), key.privateKey).toHex()

            return post(
                "users/profile-restore/enroll",
                JSONObject().put("challengeId", id).put("payload", profile)
                    .put("signatures", JSONObject().put(address, signature)),
            )
        }

        val userId = enroll(firstApp, token).getLong("userId")
        facts.put("userId", userId)
        evidence.writeText(facts.toString())
        val second = enroll(secondApp, UUID.randomUUID().toString())
        assertEquals(userId, second.getLong("userId"))

        val inbox = post(
            "users/devices/status",
            JSONObject().put("appId", firstApp).put("deviceToken", token),
            authenticated = true,
        )
        assertEquals(2, inbox.getJSONArray("devices").length())
        val alerts = inbox.getJSONArray("alerts")
        assertEquals(1, alerts.length())
        facts.put("alertId", alerts.getJSONObject(0).getString("id"))
        evidence.writeText(facts.toString())

        val deadline = SystemClock.elapsedRealtime() + 45_000L
        while (SystemClock.elapsedRealtime() < deadline) {
            val posted = manager.activeNotifications.firstOrNull {
                it.key !in before && it.notification.channelId == "PROFPAY_SECURITY"
            }
            if (posted != null) {
                val notification = posted.notification
                assertEquals("Новый вход в кошелёк", notification.extras.getString(Notification.EXTRA_TITLE))
                assertNotNull(notification.contentIntent)
                facts.put("received", true).put("channel", notification.channelId)
                evidence.writeText(facts.toString())
                manager.cancel(posted.tag, posted.id)
                instrumentation.sendStatus(0, Bundle().apply {
                    putString("pushyResult", "received, channel=PROFPAY_SECURITY, userId=$userId")
                })

                return
            }

            SystemClock.sleep(500)
        }

        error("Pushy не доставил предупреждение за 45 секунд. Событие и очередь нужно проверить на сервере.")
    }

    private fun hash(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
