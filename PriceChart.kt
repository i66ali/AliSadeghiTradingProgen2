package com.alisadeghi.tradingpro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * نمودار کندل‌استیک با محور قیمت عمودی سمت راست، اندیکاتور پورت‌شده (LinReg candles،
 * خط سیگنال، تریلینگ UT Bot، مارکرهای Buy/Sell، زون‌ها و S/R) و پنل حجم.
 */
@Composable
fun PriceChart(
    candles: List<MarketCandle>,
    result: IndicatorResult?,
    settings: IndicatorSettings,
    digits: Int,
    showLinReg: Boolean,
    showZones: Boolean,
    showSR: Boolean,
    showTrails: Boolean,
    showMarkers: Boolean,
    modifier: Modifier = Modifier,
    onTap: (Int?) -> Unit = {}
) {
    val axisW = 62.dp
    val textPaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#8B93A5")
            textSize = 10.dp.toPx()
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }
    val lastPricePaint = remember {
        android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 10.dp.toPx()
            isAntiAlias = true
            isFakeBoldText = true
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(candles.size, result) {
                detectTapGestures { offset ->
                    val bars = if (result != null) result.candles.size else candles.size
                    if (bars == 0) { onTap(null); return@detectTapGestures }
                    val plotW = size.width - axisW.toPx()
                    val visible = min(bars, 120)
                    val barW = plotW / visible
                    val idx = ((offset.x / barW).toInt()) + (bars - visible)
                    onTap(if (idx in 0 until bars) idx else null)
                }
            }
    ) {
        if (candles.isEmpty()) return@Canvas
        val plotW = size.width - axisW.toPx()
        val plotH = size.height * 0.82f
        val visible = min(candles.size, 120)
        val view = candles.takeLast(visible)
        val offsetBars = candles.size - visible

        var lo = view.minOf { it.low }
        var hi = view.maxOf { it.high }
        result?.let { r ->
            if (showLinReg) {
                r.linregCandles.takeLast(visible).forEach { lc -> lc?.let { lo = min(lo, it.low); hi = max(hi, it.high) } }
                r.signalLine.takeLast(visible).forEach { v -> if (v.isFinite()) { lo = min(lo, v); hi = max(hi, v) } }
            }
            if (showTrails) {
                r.buyTrail.takeLast(visible).forEach { v -> if (v.isFinite()) { lo = min(lo, v); hi = max(hi, v) } }
                r.sellTrail.takeLast(visible).forEach { v -> if (v.isFinite()) { lo = min(lo, v); hi = max(hi, v) } }
            }
            if (showSR) r.srLevels.forEach { (_, p) -> if (p in lo..hi * 1.3 || p in lo * 0.7..hi) { lo = min(lo, p); hi = max(hi, p) } }
            if (showZones) {
                (r.zonesUpper + r.zonesLower).forEach { (start, a, b) ->
                    if (start >= offsetBars) { lo = min(lo, min(a, b)); hi = max(hi, max(a, b)) }
                }
            }
        }
        val pad = (hi - lo) * 0.06f
        lo -= pad; hi += pad
        val range = max(hi - lo, 1e-10)

        fun yOf(p: Double): Float = (plotH - ((p - lo) / range * plotH)).toFloat()
        val barW = plotW / visible
        val bodyW = (barW * 0.62f).coerceAtLeast(1f)

        fun xOf(i: Int): Float = ((i - offsetBars) + 0.5f) * barW

        // grid + محور قیمت عمودی
        val axisTicks = 6
        val gridColor = Color(0xFF262C3A)
        for (t in 0..axisTicks) {
            val price = lo + range * t / axisTicks
            val y = yOf(price)
            drawLine(gridColor, Offset(0f, y), Offset(plotW, y), 1f)
            drawIntoCanvas { it.nativeCanvas.drawText(Formats.price(price, digits), plotW + 6.dp.toPx(), y + 3.dp.toPx(), textPaint) }
        }

        // زون‌ها
        result?.let { r ->
            if (showZones) {
                fun drawZone(z: Triple<Int, Double, Double>, col: Color) {
                    if (z.first < offsetBars) return
                    val x1 = xOf(z.first) - barW / 2
                    drawLine(col, Offset(x1, yOf(z.second)), Offset(plotW, yOf(z.second)), 8.dp.toPx())
                    drawLine(col, Offset(x1, yOf(z.third)), Offset(plotW, yOf(z.third)), 8.dp.toPx())
                }
                r.zonesUpper.forEach { drawZone(it, Color(0x55EF4444)) }
                r.zonesLower.forEach { drawZone(it, Color(0x5522C55E)) }
            }
            if (showSR) r.srLevels.forEach { (label, p) ->
                if (p > lo && p < hi) {
                    val y = yOf(p)
                    drawLine(Color(0x664C8DFF), Offset(0f, y), Offset(plotW, y), 1f)
                    drawIntoCanvas { it.nativeCanvas.drawText(label, 4.dp.toPx(), y - 3.dp.toPx(), textPaint) }
                }
            }
        }

        // کندل‌ها + LinReg overlay
        view.forEachIndexed { vi, c ->
            val i = vi + offsetBars
            val x = ((vi) + 0.5f) * barW
            val up = c.close >= c.open
            val col = if (up) Green else Red
            drawLine(col, Offset(x, yOf(c.high)), Offset(x, yOf(c.low)), 2f)
            val top = yOf(max(c.open, c.close))
            val bot = yOf(min(c.open, c.close))
            drawRect(col, Offset(x - bodyW / 2, top), androidx.compose.ui.geometry.Size(bodyW, max(bot - top, 1f)))

            result?.let { r ->
                if (showLinReg) {
                    val lc = r.linregCandles.getOrNull(i) ?: return@let
                    val lrUp = lc.close >= lc.open
                    val lcCol = if (lrUp) Color(0x8822C55E) else Color(0x88EF4444)
                    val lTop = yOf(max(lc.open, lc.close))
                    val lBot = yOf(min(lc.open, lc.close))
                    drawRect(lcCol, Offset(x - bodyW / 2, lTop), androidx.compose.ui.geometry.Size(bodyW, max(lBot - lTop, 1f)))
                }
            }
        }

        // خط سیگنال + تریلینگ
        result?.let { r ->
            fun pathOf(arr: DoubleArray, col: Color, width: Float) {
                val p = Path()
                var started = false
                for (i in offsetBars until candles.size) {
                    val v = arr[i]
                    if (!v.isFinite()) { started = false; continue }
                    val x = xOf(i)
                    val y = yOf(v)
                    if (!started) { p.moveTo(x, y); started = true } else p.lineTo(x, y)
                }
                drawPath(p, col, style = androidx.compose.ui.graphics.drawscope.Stroke(width))
            }
            if (showLinReg) pathOf(r.signalLine, Blue, 2.5f)
            if (showTrails) {
                pathOf(r.buyTrail, Color(0x9922C55E), 1.5f)
                pathOf(r.sellTrail, Color(0x99EF4444), 1.5f)
            }
            // مارکرهای Buy/Sell
            if (showMarkers) {
                val tp = android.graphics.Paint(textPaint).apply {
                    color = android.graphics.Color.WHITE; textSize = 9.dp.toPx()
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                r.buyMarkers.forEach { i ->
                    if (i >= offsetBars) {
                        val y = yOf(r.candles[i].low) + 14.dp.toPx()
                        drawIntoCanvas { it.nativeCanvas.drawText("▲BUY", xOf(i), y, tp) }
                    }
                }
                r.sellMarkers.forEach { i ->
                    if (i >= offsetBars) {
                        val y = yOf(r.candles[i].high) - 6.dp.toPx()
                        drawIntoCanvas { it.nativeCanvas.drawText("▼SELL", xOf(i), y, tp) }
                    }
                }
            }
        }

        // برچسب آخرین قیمت روی محور
        val last = candles.last()
        drawIntoCanvas {
            it.nativeCanvas.drawText(Formats.price(last.close, digits), plotW + 6.dp.toPx(), yOf(last.close).coerceIn(10f, plotH), lastPricePaint)
        }
        drawLine(White, Offset(0f, yOf(last.close)), Offset(plotW, yOf(last.close)), 1f)

        // پنل حجم
        val vols = view.map { it.volume }
        val vMax = max(vols.max(), 1e-10)
        view.forEachIndexed { vi, c ->
            val h = (c.volume / vMax * (size.height - plotH) * 0.9f).toFloat()
            drawRect(
                if (c.close >= c.open) Color(0x4422C55E) else Color(0x44EF4444),
                Offset((vi + 0.15f) * barW, size.height - h),
                androidx.compose.ui.geometry.Size(bodyW, h)
            )
        }
    }
}
