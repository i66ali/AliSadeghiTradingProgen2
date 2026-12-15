package com.alisadeghi.tradingpro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    var tab by remember { mutableStateOf(0) } // 0=چارت 1=نمادها 2=هشدارها 3=تنظیمات
    var selected by remember { mutableStateOf<SymbolInfo?>(null) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Green, background = Bg)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            Column {
                Text(
                    "Ali Sadeghi Trading Pro",
                    color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(14.dp)
                )
                if (selected != null && tab == 0) {
                    ChartScreen(symbol = selected!!, onBack = { selected = null })
                } else {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
                        when (tab) {
                            0 -> ChartTab(onPick = { selected = it })
                            1 -> SymbolsTab()
                            2 -> AlertsTab()
                            3 -> SettingsTab()
                        }
                    }
                    BottomBar(tab) { tab = it }
                }
            }
        }
    }
}

@Composable
fun BottomBar(current: Int, onChange: (Int) -> Unit) {
    val items = listOf("چارت", "نمادها", "هشدارها", "تنظیمات")
    Row(Modifier.fillMaxWidth().background(Panel).padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        items.forEachIndexed { i, t ->
            Text(t, color = if (i == current) Green else Muted, fontSize = 12.sp,
                modifier = Modifier.clickable { onChange(i) }.padding(8.dp))
        }
    }
}

@Composable
fun ChartTab(onPick: (SymbolInfo) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var symbols by remember { mutableStateOf<List<SymbolInfo>>(emptyList()) }
    var quotes by remember { mutableStateOf<Map<String, BiquoteRepository.Quote>>(emptyMap()) }
    LaunchedEffect(Unit) {
        symbols = SymbolRepository.all(context)
        scope.launch {
            while (true) {
                val m = mutableMapOf<String, BiquoteRepository.Quote>()
                Prefs.watchlist.forEach { w ->
                    runCatching { BiquoteRepository.quote(w) }.getOrNull()?.let { m[w] = it }
                }
                quotes = m
                kotlinx.coroutines.delay(5000)
            }
        }
    }
    SectionCard("واچ‌لیست من") {
        if (symbols.isEmpty()) Text("در حال بارگذاری…", color = Muted, fontSize = 12.sp)
        symbols.filter { Prefs.isWatched(it.name) }.forEach { s ->
            val q = quotes[s.name]
            Row(Modifier.fillMaxWidth().clickable { onPick(s) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(s.description, color = Muted, fontSize = 10.sp)
                }
                if (q != null) Text(Formats.price(q.bid, s.digits), color = Green, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun SymbolsTab() {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(AssetGroup.ALL) }
    var symbols by remember { mutableStateOf<List<SymbolInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { symbols = SymbolRepository.all(context); loading = false }

    OutlinedTextField(
        value = query, onValueChange = { query = it },
        label = { Text("جستجوی نماد (مثلاً EURUSD یا BTC)") },
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Green, unfocusedBorderColor = Color(0xFF2A2F3A))
    )
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(AssetGroup.ALL, AssetGroup.FOREX, AssetGroup.CRYPTO, AssetGroup.METALS, AssetGroup.INDEX, AssetGroup.COMMODITY).forEach { g ->
            Box(Modifier.clickable { group = g }
                .background(if (g == group) Green.copy(alpha = 0.2f) else Panel2, MaterialTheme.shapes.small)
                .padding(horizontal = 8.dp, vertical = 4.dp)) {
                Text(g.fa, color = if (g == group) Green else Muted, fontSize = 11.sp)
            }
        }
    }
    if (loading) Text("در حال دریافت کاتالوگ از biquote.io…", color = Muted, fontSize = 11.sp)
    val filtered = symbols.filter {
        (group == AssetGroup.ALL || BiquoteRepository.groupOf(it) == group) &&
            (query.isBlank() || it.name.contains(query, true) || it.description.contains(query, true))
    }.take(200)
    Text("${filtered.size} نماد (از ${symbols.size})", color = Muted, fontSize = 10.sp)
    filtered.forEach { s ->
        val watched = Prefs.isWatched(s.name)
        var w by remember(s.name) { mutableStateOf(watched) }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, color = White, fontSize = 13.sp)
                Text(s.type + (if (s.exchange.isNotBlank()) " · " + s.exchange else ""), color = Muted, fontSize = 9.sp)
            }
            Text(if (w) "★" else "☆", color = Amber, fontSize = 18.sp, modifier = Modifier.clickable {
                w = !w
                if (w) Prefs.addWatch(s.name) else Prefs.removeWatch(s.name)
            })
        }
    }
}

@Composable
fun AlertsTab() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf(Prefs.history(context)) }
    SectionCard("پایش پس‌زمینه") {
        var svc by remember { mutableStateOf(Prefs.serviceEnabled) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("پایش در پس‌زمینه (سرویس)", color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = svc, onCheckedChange = {
                svc = it; Prefs.serviceEnabled = it
                if (it) AlertService.start(context) else AlertService.stop(context)
            })
        }
        var poll by remember { mutableStateOf(Prefs.pollSeconds.toString()) }
        OutlinedTextField(value = poll, onValueChange = { poll = it.filter { c -> c.isDigit() } },
            label = { Text("فاصله اسکن (ثانیه)") }, modifier = Modifier.fillMaxWidth())
        TextButton(onClick = { Prefs.pollSeconds = (poll.toIntOrNull() ?: 60).coerceIn(20, 600); poll = Prefs.pollSeconds.toString() }) {
            Text("ذخیره فاصله اسکن", color = Green)
        }
        Button(onClick = {
            scope.launch {
                val all = SymbolRepository.all(context)
                AlertsEngine.scanWatchlist(context, all, listOf("5m", "15m", "1h"), Prefs.indicator)
                history = Prefs.history(context)
            }
        }, colors = ButtonDefaults.buttonColors(containerColor = Green)) { Text("اسکن دستی الان") }
    }
    SectionCard("تلگرام (اختیاری)") {
        var token by remember { mutableStateOf(Prefs.telegramToken) }
        var chat by remember { mutableStateOf(Prefs.telegramChat) }
        var status by remember { mutableStateOf("") }
        OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("Bot Token") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = chat, onValueChange = { chat = it }, label = { Text("Chat ID") }, modifier = Modifier.fillMaxWidth())
        Row {
            TextButton(onClick = {
                Prefs.telegramToken = token; Prefs.telegramChat = chat
                status = if (SignalNotifications.sendTelegram(token, chat, "✅ اتصال Trading Pro تست شد"))
                    "ارسال موفق" else "ارسال ناموفق"
            }) { Text("فعالسازی + تست", color = Green) }
            Text(status, color = Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
        }
    }
    SectionCard("تاریخچه سیگنال‌ها") {
        if (history.isEmpty()) Text("هنوز سیگنالی ثبت نشده", color = Muted, fontSize = 11.sp)
        history.forEach { Text(it, color = Muted, fontSize = 10.sp) }
        TextButton(onClick = { Prefs.clearHistory(); history = emptyList() }) { Text("پاک کردن تاریخچه", color = Red) }
    }
}

@Composable
fun SettingsTab(onSave: (IndicatorSettings) -> Unit = {}) {
    var s by remember { mutableStateOf(Prefs.indicator) }
    SectionCard("اندیکاتور روی چارت") {
        SwitchRow("تریلینگ خرید UT Bot", s.showTrailBuy) { s = s.copy(showTrailBuy = it) }
        SwitchRow("تریلینگ فروش UT Bot", s.showTrailSell) { s = s.copy(showTrailSell = it) }
        NumberRow("حساسیت خرید", s.aBuy) { s = s.copy(aBuy = it) }
        NumberRow("دوره ATR خرید", s.cBuy.toDouble()) { s = s.copy(cBuy = it.toInt()) }
        NumberRow("حساسیت فروش", s.aSell) { s = s.copy(aSell = it) }
        NumberRow("دوره ATR فروش", s.cSell.toDouble()) { s = s.copy(cSell = it.toInt()) }
        SwitchRow("کندل‌های LinReg", s.linReg) { s = s.copy(linReg = it) }
        NumberRow("طول رگرسیون", s.linregLength.toDouble()) { s = s.copy(linregLength = it.toInt()) }
        NumberRow("هموارسازی سیگنال", s.signalLength.toDouble()) { s = s.copy(signalLength = it.toInt()) }
        SwitchRow("سیگنال SMA (در غیر این صورت EMA)", s.smaSignal) { s = s.copy(smaSignal = it) }
        SwitchRow("زون‌های Longevity", s.showZones) { s = s.copy(showZones = it) }
        NumberRow("طول Longevity", s.longevityLength.toDouble()) { s = s.copy(longevityLength = it.toInt()) }
        SwitchRow("خطوط حمایت و مقاومت", s.showSR) { s = s.copy(showSR = it) }
        SwitchRow("پنل داشبورد", s.showDashboard) { s = s.copy(showDashboard = it) }
    }
    SectionCard("اندیکاتورهای پنل") {
        NumberRow("MACD Fast", s.macdFast.toDouble()) { s = s.copy(macdFast = it.toInt()) }
        NumberRow("MACD Slow", s.macdSlow.toDouble()) { s = s.copy(macdSlow = it.toInt()) }
        NumberRow("MACD Signal", s.macdSignal.toDouble()) { s = s.copy(macdSignal = it.toInt()) }
        NumberRow("Stoch Length", s.stochLength.toDouble()) { s = s.copy(stochLength = it.toInt()) }
        NumberRow("RSI Length", s.rsiLength.toDouble()) { s = s.copy(rsiLength = it.toInt()) }
    }
    Button(
        onClick = { Prefs.indicator = s; onSave(s) },
        colors = ButtonDefaults.buttonColors(containerColor = Green),
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)
    ) { Text("ذخیره تنظیمات", color = Color.Black) }
}

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun NumberRow(title: String, value: Double, onChange: (Double) -> Unit) {
    var txt by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = txt, onValueChange = { v -> txt = v; v.toDoubleOrNull()?.let(onChange) },
        label = { Text(title) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp, color = White)
    )
}
