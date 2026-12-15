package com.alisadeghi.tradingpro

import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class IndicatorSettings(
    val aBuy: Double = 2.0, val cBuy: Int = 1,
    val aSell: Double = 2.0, val cSell: Int = 1,
    val showTrailBuy: Boolean = false, val showTrailSell: Boolean = false,
    val signalLength: Int = 7, val smaSignal: Boolean = true,
    val linReg: Boolean = true, val linregLength: Int = 11,
    val showZones: Boolean = true, val longevityLength: Int = 5,
    val showSR: Boolean = true,
    val showDashboard: Boolean = true,
    val macdFast: Int = 12, val macdSlow: Int = 26, val macdSignal: Int = 9,
    val stochLength: Int = 14, val stochK: Int = 3, val stochD: Int = 3,
    val rsiLength: Int = 14
) {
    fun toJson(): String = JSONObject().apply {
        put("aBuy", aBuy); put("cBuy", cBuy); put("aSell", aSell); put("cSell", cSell)
        put("stb", showTrailBuy); put("sts", showTrailSell)
        put("sl", signalLength); put("smaSig", smaSignal); put("lr", linReg); put("lrl", linregLength)
        put("zones", showZones); put("lz", longevityLength); put("sr", showSR); put("dash", showDashboard)
        put("mf", macdFast); put("ms", macdSlow); put("msg", macdSignal)
        put("stl", stochLength); put("sk", stochK); put("sd", stochD); put("rsi", rsiLength)
    }.toString()

    companion object {
        fun fromJson(s: String): IndicatorSettings {
            if (s.isBlank()) return IndicatorSettings()
            return runCatching {
                val o = JSONObject(s)
                IndicatorSettings(
                    aBuy = o.optDouble("aBuy", 2.0), cBuy = o.optInt("cBuy", 1),
                    aSell = o.optDouble("aSell", 2.0), cSell = o.optInt("cSell", 1),
                    showTrailBuy = o.optBoolean("stb"), showTrailSell = o.optBoolean("sts"),
                    signalLength = o.optInt("sl", 7), smaSignal = o.optBoolean("smaSig", true),
                    linReg = o.optBoolean("lr", true), linregLength = o.optInt("lrl", 11),
                    showZones = o.optBoolean("zones", true), longevityLength = o.optInt("lz", 5),
                    showSR = o.optBoolean("sr", true), showDashboard = o.optBoolean("dash", true),
                    macdFast = o.optInt("mf", 12), macdSlow = o.optInt("ms", 26), macdSignal = o.optInt("msg", 9),
                    stochLength = o.optInt("stl", 14), stochK = o.optInt("sk", 3), stochD = o.optInt("sd", 3),
                    rsiLength = o.optInt("rsi", 14)
                )
            }.getOrDefault(IndicatorSettings())
        }
    }
}

data class LinRegCandle(val open: Double, val high: Double, val low: Double, val close: Double)

data class IndicatorResult(
    val candles: List<MarketCandle>,
    val linregCandles: List<LinRegCandle?>,
    val signalLine: DoubleArray,
    val buyTrail: DoubleArray,
    val sellTrail: DoubleArray,
    val buyMarkers: List<Int>,
    val sellMarkers: List<Int>,
    val position: Int,
    val lastBuyBar: Int?,
    val lastSellBar: Int?,
    val srLevels: List<Pair<String, Double>>,
    val zonesUpper: List<Triple<Int, Double, Double>>,
    val zonesLower: List<Triple<Int, Double, Double>>,
    val dashboard: String
) {
    fun isBuyOnLastBar(): Boolean = buyMarkers.lastOrNull() == candles.lastIndex
    fun isSellOnLastBar(): Boolean = sellMarkers.lastOrNull() == candles.lastIndex
}

object IndicatorEngine {

    /** پورت کامل اندیکاتور Pine (UT Bot + LinReg + Longevity Zones + S/R + Dashboard) */
    fun compute(closed: List<MarketCandle>, s: IndicatorSettings): IndicatorResult {
        val n = closed.size
        val open = DoubleArray(n) { closed[it].open }
        val high = DoubleArray(n) { closed[it].high }
        val low = DoubleArray(n) { closed[it].low }
        val close = DoubleArray(n) { closed[it].close }
        val vol = DoubleArray(n) { closed[it].volume }

        // ---------- UT Bot ----------
        val buyEnabled = s.cBuy > 0 && s.aBuy > 0
        val sellEnabled = s.cSell > 0 && s.aSell > 0
        val atrBuy = if (buyEnabled) atr(close, high, low, s.cBuy) else DoubleArray(n) { Double.NaN }
        val atrSell = if (sellEnabled) atr(close, high, low, s.cSell) else DoubleArray(n) { Double.NaN }

        val trailBuy = DoubleArray(n) { Double.NaN }
        val trailSell = DoubleArray(n) { Double.NaN }
        for (i in 0 until n) {
            if (buyEnabled) {
                val nl = s.aBuy * atrBuy[i]
                trailBuy[i] = if (i == 0 || !trailBuy[i - 1].isFinite()) close[i] - nl
                else if (close[i] > trailBuy[i - 1] && close[i - 1] > trailBuy[i - 1])
                    max(trailBuy[i - 1], close[i] - nl)
                else if (close[i] < trailBuy[i - 1] && close[i - 1] < trailBuy[i - 1])
                    min(trailBuy[i - 1], close[i] + nl)
                else if (close[i] > trailBuy[i - 1]) close[i] - nl else close[i] + nl
            }
            if (sellEnabled) {
                val nl = s.aSell * atrSell[i]
                trailSell[i] = if (i == 0 || !trailSell[i - 1].isFinite()) close[i] + nl
                else if (close[i] > trailSell[i - 1] && close[i - 1] > trailSell[i - 1])
                    max(trailSell[i - 1], close[i] - nl)
                else if (close[i] < trailSell[i - 1] && close[i - 1] < trailSell[i - 1])
                    min(trailSell[i - 1], close[i] + nl)
                else if (close[i] > trailSell[i - 1]) close[i] - nl else close[i] + nl
            }
        }

        val buyMarkers = mutableListOf<Int>()
        val sellMarkers = mutableListOf<Int>()
        var pos = 0
        var lastBuy: Int? = null
        var lastSell: Int? = null
        for (i in 1 until n) {
            val rawBuy = buyEnabled && close[i] > trailBuy[i] &&
                close[i - 1] <= trailBuy[i - 1]
            val rawSell = sellEnabled && close[i] < trailSell[i] &&
                close[i - 1] >= trailSell[i - 1]
            if (rawBuy && pos <= 0) { buyMarkers.add(i); lastBuy = i; pos = 1 }
            else if (rawSell && pos >= 0) { sellMarkers.add(i); lastSell = i; pos = -1 }
        }

        // ---------- LinReg candles ----------
        val lrO = if (s.linReg) linreg(open, s.linregLength) else open
        val lrH = if (s.linReg) linreg(high, s.linregLength) else high
        val lrL = if (s.linReg) linreg(low, s.linregLength) else low
        val lrC = if (s.linReg) linreg(close, s.linregLength) else close
        val sigRaw = lrC
        val signalLine = if (s.smaSignal) smaSafe(sigRaw, s.signalLength) else emaArr(sigRaw, s.signalLength)

        // ---------- Longevity Zones ----------
        val zonesUpper = mutableListOf<Triple<Int, Double, Double>>() // start, top, bot
        val zonesLower = mutableListOf<Triple<Int, Double, Double>>()
        if (s.showZones && n > 25) {
            val halfAtr = atr(close, high, low, 20).let { a ->
                DoubleArray(n) { i -> if (a[i].isFinite()) a[i] * 0.5 else Double.NaN }
            }
            for (i in 1 until n) {
                val hh = (i - s.longevityLength + 1..i).maxOf { high[it] }
                val ll = (i - s.longevityLength + 1..i).minOf { low[it] }
                val hhPrev = if (i > s.longevityLength) (i - s.longevityLength..i - 1).maxOf { high[it] } else Double.NEGATIVE_INFINITY
                val llPrev = if (i > s.longevityLength) (i - s.longevityLength..i - 1).minOf { low[it] } else Double.POSITIVE_INFINITY
                if (high[i - 1] == hhPrev && high[i] < hh && halfAtr[i].isFinite())
                    zonesUpper.add(Triple(i - 1, hh, hh - halfAtr[i]))
                if (low[i - 1] == llPrev && low[i] > ll && halfAtr[i].isFinite())
                    zonesLower.add(Triple(i - 1, ll + halfAtr[i], ll))
                zonesUpper.removeAll { it.first < i && high[i] > it.second }
                zonesLower.removeAll { it.first < i && low[i] < it.third }
                while (zonesUpper.size > 10) zonesUpper.removeAt(0)
                while (zonesLower.size > 10) zonesLower.removeAt(0)
            }
        }

        // ---------- S/R ----------
        val srLevels = mutableListOf<Pair<String, Double>>()
        if (s.showSR) {
            for (w in intArrayOf(1000, 750, 500, 250, 100, 50, 10)) {
                if (n >= w) {
                    val hi = (n - w until n).maxOf { high[it] }
                    val lo = (n - w until n).minOf { low[it] }
                    srLevels.add("R$w" to hi)
                    srLevels.add("S$w" to lo)
                }
            }
        }

        return IndicatorResult(
            candles = closed, linregCandles = List(n) { i -> LinRegCandle(lrO[i], lrH[i], lrL[i], lrC[i]) },
            signalLine = signalLine, buyTrail = trailBuy, sellTrail = trailSell,
            buyMarkers = buyMarkers, sellMarkers = sellMarkers, position = pos,
            lastBuyBar = lastBuy, lastSellBar = lastSell, srLevels = srLevels,
            zonesUpper = zonesUpper, zonesLower = zonesLower,
            dashboard = dashboard(closed, s, pos, if (pos == 1) trailBuy.last() else trailSell.last())
        )
    }

    // ---------- indicators ----------
    fun atr(c: DoubleArray, h: DoubleArray, l: DoubleArray, len: Int): DoubleArray {
        val n = c.size
        val tr = DoubleArray(n)
        for (i in 0 until n)
            tr[i] = if (i == 0) h[i] - l[i]
            else max(h[i] - l[i], max(Math.abs(h[i] - c[i - 1]), Math.abs(l[i] - c[i - 1])))
        val out = DoubleArray(n) { Double.NaN }
        if (n < len) return out
        var sum = 0.0
        for (i in 0 until len) sum += tr[i]
        var prev = sum / len
        out[len - 1] = prev
        for (i in len until n) { prev = (prev * (len - 1) + tr[i]) / len; out[i] = prev }
        return out
    }

    fun linreg(src: DoubleArray, len: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        if (len < 2) return src.copyOf()
        var sx = 0.0; var sxx = 0.0
        for (i in 0 until len) { sx += i; sxx += i.toDouble() * i }
        val denom = len * sxx - sx * sx
        for (i in len - 1 until n) {
            var sy = 0.0; var sxy = 0.0
            for (j in 0 until len) { val v = src[i - len + 1 + j]; sy += v; sxy += j * v }
            val slope = (len * sxy - sx * sy) / denom
            val intercept = (sy - slope * sx) / len
            out[i] = intercept + slope * (len - 1)
        }
        return out
    }

    fun smaSafe(v: DoubleArray, len: Int): DoubleArray {
        val n = v.size
        val out = DoubleArray(n) { Double.NaN }
        for (i in len - 1 until n) {
            var sum = 0.0; var bad = false
            for (j in i - len + 1..i) { if (!v[j].isFinite()) { bad = true; break }; sum += v[j] }
            if (!bad) out[i] = sum / len
        }
        return out
    }

    fun emaArr(v: DoubleArray, len: Int): DoubleArray {
        val n = v.size
        val out = DoubleArray(n) { Double.NaN }
        val k = 2.0 / (len + 1)
        var started = false
        var prev = 0.0
        for (i in 0 until n) {
            if (!v[i].isFinite()) continue
            prev = if (!started) { started = true; v[i] } else v[i] * k + prev * (1 - k)
            out[i] = prev
        }
        return out
    }

    fun rsi(c: DoubleArray, len: Int): DoubleArray {
        val n = c.size
        val out = DoubleArray(n) { Double.NaN }
        if (n <= len) return out
        var g = 0.0; var ls = 0.0
        for (i in 1..len) { val d = c[i] - c[i - 1]; if (d > 0) g += d else ls -= d }
        var ag = g / len; var al = ls / len
        out[len] = if (al == 0.0) 100.0 else 100.0 - 100.0 / (1 + ag / al)
        for (i in len + 1 until n) {
            val d = c[i] - c[i - 1]
            ag = (ag * (len - 1) + max(d, 0.0)) / len
            al = (al * (len - 1) + max(-d, 0.0)) / len
            out[i] = if (al == 0.0) 100.0 else 100.0 - 100.0 / (1 + ag / al)
        }
        return out
    }

    /** داشبورد بازاری، معادل بخش Dashboard در Pine */
    fun dashboard(closed: List<MarketCandle>, s: IndicatorSettings, pos: Int, trail: Double): String {
        val n = closed.size
        if (n < 30) return ""
        val c = DoubleArray(n) { closed[it].close }
        val h = DoubleArray(n) { closed[it].high }
        val l = DoubleArray(n) { closed[it].low }
        val v = DoubleArray(n) { closed[it].volume }
        val a = atr(c, h, l, 14)
        val aSma = smaSafe(a, 20)
        val vol = v.last()
        val vMa = smaSafe(v, 20).last()
        val rsi = rsi(c, s.rsiLength).last()
        val macdEmaF = emaArr(c, s.macdFast); val macdEmaS = emaArr(c, s.macdSlow)
        val macdLine = DoubleArray(n) { if (macdEmaF[it].isFinite() && macdEmaS[it].isFinite()) macdEmaF[it] - macdEmaS[it] else Double.NaN }
        val macdSig = emaArr(macdLine, s.macdSignal)
        val macdBias = macdLine.last() > macdSig.last()
        val hh = h.slice(n - 20 until n).max(); val ll = l.slice(n - 20 until n).min()
        val rangePct = (hh - ll) / max(ll, 1e-10) * 100
        val digits = guessDigits(c.last())
        val sb = StringBuilder()
        sb.append("📊 وضعیت بازار\n")
        sb.append("نوسان (رنج ۲۰ کندل): ").append(Formats.num(rangePct)).append("%\n")
        sb.append("حجم: ").append(Formats.num(vol)).append(if (vol > vMa) " 🟢 بالای میانگین" else " 🔴 زیر میانگین").append("\n")
        sb.append("MACD: ").append(if (macdBias) "🟢 صعودی" else "🔴 نزولی").append("\n")
        sb.append("RSI(").append(s.rsiLength).append("): ").append(Formats.num(rsi)).append("\n")
        sb.append("ATR(14): ").append(Formats.price(a.last(), digits)).append("\n")
        sb.append("پوزیشن سیگنال: ").append(if (pos == 1) "LONG" else if (pos == -1) "SHORT" else "—").append("\n")
        if (trail.isFinite())
            sb.append("حد ضرر متحرک: ").append(Formats.price(trail, digits))
        return sb.toString()
    }

    fun guessDigits(p: Double): Int = when {
        p >= 1000 -> 2; p >= 10 -> 2; p >= 1 -> 4; p >= 0.01 -> 5; else -> 8
    }
}
