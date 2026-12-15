package com.alisadeghi.tradingpro

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(c: Context) {
        if (!::sp.isInitialized) sp = c.getSharedPreferences("tradingpro", Context.MODE_PRIVATE)
    }

    private fun check() {
        if (!::sp.isInitialized) throw IllegalStateException("Prefs.init not called")
    }

    var alertsEnabled: Boolean
        get() = sp.getBoolean("alerts", false)
        set(v) = sp.edit().putBoolean("alerts", v).apply()

    var serviceEnabled: Boolean
        get() = sp.getBoolean("service", false)
        set(v) = sp.edit().putBoolean("service", v).apply()

    var pollSeconds: Int
        get() = sp.getInt("poll", 60)
        set(v) = sp.edit().putInt("poll", v.coerceIn(20, 600)).apply()

    var telegramToken: String
        get() = sp.getString("tg_token", "") ?: ""
        set(v) = sp.edit().putString("tg_token", v.trim()).apply()

    var telegramChat: String
        get() = sp.getString("tg_chat", "") ?: ""
        set(v) = sp.edit().putString("tg_chat", v.trim()).apply()

    var watchlist: Set<String>
        get() = sp.getStringSet("watch", null)?.toSet()
            ?: setOf("EURUSD", "GBPUSD", "XAUUSD", "BTCUSD", "ETHUSD")
        set(v) = sp.edit().putStringSet("watch", v).apply()

    fun addWatch(name: String) { watchlist = watchlist + name }
    fun removeWatch(name: String) { watchlist = watchlist - name }
    fun isWatched(name: String): Boolean = watchlist.contains(name)

    var indicator: IndicatorSettings
        get() = IndicatorSettings.fromJson(sp.getString("ind_settings", null) ?: "")
        set(v) = sp.edit().putString("ind_settings", v.toJson()).apply()

    fun history(context: Context): List<String> =
        (sp.getString("alert_history", "") ?: "").split("\n").filter { it.isNotBlank() }.reversed()

    fun addHistory(context: Context, line: String) {
        val h = ((sp.getString("alert_history", "") ?: "").split("\n").filter { it.isNotBlank() } + line).takeLast(100)
        sp.edit().putString("alert_history", h.joinToString("\n")).apply()
    }

    fun clearHistory() = sp.edit().putString("alert_history", "").apply()

    private fun seenKeys(): MutableSet<String> =
        (sp.getStringSet("seen", null) ?: emptySet()).toMutableSet()

    /** هر سیگنال فقط یک‌بار برای هر کندل بسته‌شده ارسال می‌شود. */
    fun claim(key: String): Boolean {
        val s = seenKeys()
        if (!s.add(key)) return false
        sp.edit().putStringSet("seen", s).apply()
        return true
    }
}
