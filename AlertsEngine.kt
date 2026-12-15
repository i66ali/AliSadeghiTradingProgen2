package com.alisadeghi.tradingpro

import android.content.Context

/**
 * موتور هشدار: روی آخرین کندلِ بسته‌شده سیگنال اندیکاتور را چک می‌کند.
 * هر کندل فقط یک‌بار هشدار می‌دهد (کلید یکتا symbol|tf|time|side).
 */
object AlertsEngine {

    fun scanSymbol(context: Context, symbol: String, tf: String, settings: IndicatorSettings, digits: Int) {
        val candles = runCatching { kotlinx.coroutines.runBlocking { BiquoteRepository.ohlc(symbol, tf, 200) } }.getOrNull()
            ?: return
        val closed = candles.filter { !it.isOpen }
        if (closed.size < 30) return
        val res = IndicatorEngine.compute(closed, settings)
        val last = closed.last()
        if (res.isBuyOnLastBar()) fire(context, symbol, tf, "BUY", last, digits)
        if (res.isSellOnLastBar()) fire(context, symbol, tf, "SELL", last, digits)
    }

    private fun fire(context: Context, symbol: String, tf: String, side: String, candle: MarketCandle, digits: Int) {
        val key = "$symbol|$tf|${candle.time}|$side"
        if (!Prefs.claim(key)) return
        if (!Prefs.alertsEnabled) return
        val d = if (digits > 0) digits else IndicatorEngine.guessDigits(candle.close)
        SignalNotifications.notifySignal(context, symbol, tf, side, candle.close, d)
        val tg = "▲ $side $symbol $tf @ " + Formats.price(candle.close, d)
        if (Prefs.telegramToken.isNotBlank() && Prefs.telegramChat.isNotBlank())
            SignalNotifications.sendTelegram(Prefs.telegramToken, Prefs.telegramChat, tg)
        Prefs.addHistory(context, "${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(candle.time))} | $symbol | $tf | $side | " + Formats.price(candle.close, d))
    }

    /** اسکن همه نمادهای واچ‌لیست روی تایم‌فریم‌های فعال */
    fun scanWatchlist(context: Context, symbols: List<SymbolInfo>, tfs: List<String>, settings: IndicatorSettings) {
        symbols.filter { Prefs.isWatched(it.name) }.forEach { s ->
            tfs.forEach { tf -> runCatching { scanSymbol(context, s.name, tf, settings, s.digits) } }
        }
    }
}
