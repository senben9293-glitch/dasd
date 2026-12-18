package com.example.smsgateway

import android.content.Context

/**
 * Basit SharedPreferences sarmalayıcı: bot token, izinli chat id ve
 * son işlenen Telegram update_id burada tutulur.
 */
object Prefs {
    private const val FILE = "sms_gateway_prefs"
    private const val KEY_BOT_TOKEN = "bot_token"
    private const val KEY_CHAT_ID = "allowed_chat_id"
    private const val KEY_LAST_UPDATE_ID = "last_update_id"
    private const val KEY_SERVICE_RUNNING = "service_running"

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun saveConfig(context: Context, botToken: String, allowedChatId: String) {
        prefs(context).edit()
            .putString(KEY_BOT_TOKEN, botToken.trim())
            .putString(KEY_CHAT_ID, allowedChatId.trim())
            .apply()
    }

    fun botToken(context: Context): String =
        prefs(context).getString(KEY_BOT_TOKEN, "") ?: ""

    fun allowedChatId(context: Context): String =
        prefs(context).getString(KEY_CHAT_ID, "") ?: ""

    fun lastUpdateId(context: Context): Long =
        prefs(context).getLong(KEY_LAST_UPDATE_ID, 0L)

    fun setLastUpdateId(context: Context, id: Long) {
        prefs(context).edit().putLong(KEY_LAST_UPDATE_ID, id).apply()
    }

    fun setServiceRunning(context: Context, running: Boolean) {
        prefs(context).edit().putBoolean(KEY_SERVICE_RUNNING, running).apply()
    }

    fun isServiceRunning(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SERVICE_RUNNING, false)
}
