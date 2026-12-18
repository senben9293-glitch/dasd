package com.example.smsgateway

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Telefon yeniden başlatıldığında, servis daha önce kullanıcı tarafından
 * başlatılmış ve ayarlar kayıtlıysa servisi otomatik tekrar başlatır.
 * İstemiyorsan AndroidManifest.xml'den BOOT_COMPLETED receiver'ını kaldırabilirsin.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val wasRunning = Prefs.isServiceRunning(context)
        val hasConfig = Prefs.botToken(context).isNotBlank() &&
                Prefs.allowedChatId(context).isNotBlank()

        if (wasRunning && hasConfig) {
            TelegramPollingService.start(context)
        }
    }
}
