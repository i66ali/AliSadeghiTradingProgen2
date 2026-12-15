package com.alisadeghi.tradingpro

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** کاتالوگ نمادها: از biquote.io/api/symbols با کش محلی + لیست پشتیبان آفلاین */
object SymbolRepository {

    private const val CACHE_FILE = "symbols_cache.json"
    private var cache: List<SymbolInfo>? = null

    suspend fun all(context: Context): List<SymbolInfo> = withContext(Dispatchers.IO) {
        cache?.let { return@withContext it }
        // 1) کش محلی
        val f = java.io.File(context.filesDir, CACHE_FILE)
        if (f.exists()) {
            runCatching { fromJson(f.readText()) }.getOrNull()?.let {
                cache = it
                return@withContext it
            }
        }
        // 2) شبکه
        val online = runCatching { BiquoteRepository.symbols() }.getOrNull()
        if (!online.isNullOrEmpty()) {
            cache = online
            runCatching { f.writeText(toJson(online)) }
            return@withContext online
        }
        // 3) پشتیبان آفلاین
        cache = fallback()
        fallback()
    }

    private fun toJson(list: List<SymbolInfo>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                org.json.JSONObject()
                    .put("name", s.name).put("description", s.description)
                    .put("type", s.type).put("exchange", s.exchange).put("digits", s.digits)
            )
        }
        return arr.toString()
    }

    private fun fromJson(text: String): List<SymbolInfo> {
        val arr = org.json.JSONArray(text)
        val out = mutableListOf<SymbolInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(SymbolInfo(o.getString("name"), o.optString("description"), o.optString("type"), o.optString("exchange"), o.optInt("digits", 2), true))
        }
        return out
    }

    private fun fx(vararg p: String): List<SymbolInfo> =
        p.map { SymbolInfo(it, it, "Forex", "FX", if (it.endsWith("JPY")) 3 else 5, true) }

    private fun crypto(vararg p: String): List<SymbolInfo> =
        p.map { SymbolInfo(it, it, "Crypto", "CRYPTO", 2, true) }

    private fun fallback(): List<SymbolInfo> {
        val out = mutableListOf<SymbolInfo>()
        val majors = listOf("EURUSD", "GBPUSD", "USDJPY", "USDCHF", "AUDUSD", "USDCAD", "NZDUSD")
        val crosses = listOf("EURGBP", "EURJPY", "EURAUD", "EURCAD", "EURCHF", "EURNZD", "GBPJPY", "GBPAUD", "GBPCAD", "GBPCHF", "GBPNZD", "AUDJPY", "AUDCAD", "AUDCHF", "AUDNZD", "CADJPY", "CADCHF", "CHFJPY", "NZDJPY", "NZDCAD", "NZDCHF")
        val metals = listOf("XAUUSD", "XAGUSD", "XPTUSD", "XPDUSD")
        val cryptos = listOf("BTCUSD", "ETHUSD", "BNBUSD", "SOLUSD", "XRPUSD", "ADAUSD", "DOGEUSD", "AVAXUSD", "DOTUSD", "LINKUSD", "MATICUSD", "LTCUSD", "TRXUSD", "TONUSD", "SHIBUSD", "PEPEUSDT", "BTCUSDT", "ETHUSDT")
        val indices = listOf("US30", "NAS100", "SPX500", "GER40", "UK100", "JP225", "US2000")
        val commodities = listOf("WTIUSD", "BRENTUSD", "NATGASUSD", "COPPER")
        out += fx(*majors.toTypedArray())
        out += fx(*crosses.toTypedArray())
        out += metals.map { SymbolInfo(it, it, "Metal", "METALS", if (it == "XAUUSD") 2 else 3, true) }
        out += crypto(*cryptos.toTypedArray())
        out += indices.map { SymbolInfo(it, "Index " + it, "Index", "INDEX", 1, true) }
        out += commodities.map { SymbolInfo(it, it, "Commodity", "CMDTY", 3, true) }
        return out.sortedBy { it.name }
    }
}
