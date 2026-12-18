package com.example.smsgateway

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.telephony.SmsManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Telegram botunu long-polling ile dinleyen, izinli chat'ten gelen
 * "/sms <numara> <mesaj>" komutlarıyla SMS gönderen foreground servis.
 *
 * Şeffaflık kuralları (bilerek böyle tasarlandı, kaldırma):
 *  - Servis çalışırken HER ZAMAN kalıcı bir bildirim gösterilir.
 *  - Gönderilen HER SMS için ayrı bir bildirim daha gösterilir.
 *  - Sadece ayarlarda kayıtlı ALLOWED_CHAT_ID'den gelen komutlar işlenir.
 */
class TelegramPollingService : Service() {

    companion object {
        private const val CHANNEL_ID = "sms_gateway_channel"
        private const val CHANNEL_ID_EVENTS = "sms_gateway_events_channel"
        private const val NOTIF_ID_FOREGROUND = 1
        private const val NOTIF_ID_EVENTS_BASE = 1000
        const val ACTION_STOP = "com.example.smsgateway.action.STOP"

        fun start(context: Context) {
            val intent = Intent(context, TelegramPollingService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TelegramPollingService::class.java))
            Prefs.setServiceRunning(context, false)
        }
    }

    private var job: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO)
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS) // long polling icin uzun timeout
        .build()

    private var eventNotifCounter = NOTIF_ID_EVENTS_BASE

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIF_ID_FOREGROUND, buildForegroundNotification())
        Prefs.setServiceRunning(this, true)

        if (job == null || job?.isActive == false) {
            job = scope.launch { pollLoop() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        Prefs.setServiceRunning(this, false)
        job?.cancel()
        scope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun pollLoop() {
        val botToken = Prefs.botToken(this)
        if (botToken.isBlank()) {
            stopSelf()
            return
        }

        while (true) {
            try {
                val lastUpdateId = Prefs.lastUpdateId(this)
                val url = "https://api.telegram.org/bot$botToken/getUpdates" +
                        "?timeout=30&offset=${lastUpdateId + 1}"

                val request = Request.Builder().url(url).build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string() ?: return@use
                    val json = JSONObject(body)
                    if (!json.optBoolean("ok", false)) return@use

                    val results: JSONArray = json.getJSONArray("result")
                    for (i in 0 until results.length()) {
                        val update = results.getJSONObject(i)
                        val updateId = update.getLong("update_id")
                        handleUpdate(update, botToken)
                        Prefs.setLastUpdateId(this, updateId)
                    }
                }
            } catch (e: Exception) {
                // Ağ hatası: kısa bekleyip tekrar dene
                delay(5000)
            }
        }
    }

    private fun handleUpdate(update: JSONObject, botToken: String) {
        val message = update.optJSONObject("message") ?: return
        val text = message.optString("text", "")
        val chat = message.optJSONObject("chat") ?: return
        val chatId = chat.optLong("id", Long.MIN_VALUE)
        val allowedChatId = Prefs.allowedChatId(this)

        if (allowedChatId.isBlank() || chatId.toString() != allowedChatId) {
            // izinli olmayan chat'ten gelen komutları yok say
            return
        }

        if (!text.startsWith("/sms")) return

        // format: /sms +905XXXXXXXXX Mesaj metni burada
        val rest = text.removePrefix("/sms").trim()
        val parts = rest.split(Regex("\\s+"), limit = 2)
        if (parts.size < 2 || parts[0].isBlank() || parts[1].isBlank()) {
            replyToTelegram(
                botToken, chatId,
                "Kullanım: /sms +905XXXXXXXXX Mesaj metni"
            )
            return
        }

        val phoneNumber = parts[0]
        val smsText = parts[1]

        val sent = sendSms(phoneNumber, smsText)
        if (sent) {
            showEventNotification(phoneNumber, smsText)
            replyToTelegram(botToken, chatId, "✅ Gönderildi: $phoneNumber")
        } else {
            replyToTelegram(botToken, chatId, "❌ Gönderilemedi (izin eksik olabilir): $phoneNumber")
        }
    }

    private fun sendSms(phoneNumber: String, text: String): Boolean {
        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(text)
            smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
            true
        } catch (e: SecurityException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    private fun replyToTelegram(botToken: String, chatId: Long, text: String) {
        try {
            val url = "https://api.telegram.org/bot$botToken/sendMessage"
            val formBody = okhttp3.FormBody.Builder()
                .add("chat_id", chatId.toString())
                .add("text", text)
                .build()
            val request = Request.Builder().url(url).post(formBody).build()
            client.newCall(request).execute().close()
        } catch (_: Exception) {
            // bildirim gönderilemezse sessizce gec
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)

            val foregroundChannel = NotificationChannel(
                CHANNEL_ID,
                "SMS Gateway Servisi",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Servisin çalıştığını gösteren kalıcı bildirim"
            }

            val eventsChannel = NotificationChannel(
                CHANNEL_ID_EVENTS,
                "Gönderilen SMS'ler",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Bu uygulamanın gönderdiği her SMS için bildirim"
            }

            manager.createNotificationChannel(foregroundChannel)
            manager.createNotificationChannel(eventsChannel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val stopIntent = Intent(this, TelegramPollingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("SMS Gateway aktif")
            .setContentText("Telegram üzerinden gelecek SMS komutları dinleniyor")
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Durdur", stopPendingIntent)
            .build()
    }

    private fun showEventNotification(phoneNumber: String, text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        val notif = NotificationCompat.Builder(this, CHANNEL_ID_EVENTS)
            .setContentTitle("SMS gönderildi: $phoneNumber")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setAutoCancel(true)
            .build()
        manager.notify(eventNotifCounter++, notif)
    }
}
