package com.melyvn.forexpro

import android.os.Bundle
import android.Manifest
import android.content.Context
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import android.speech.tts.TextToSpeech
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

private val AppBg = Color(0xFF090E17)
private val Panel = Color(0xFF121B29)
private val Panel2 = Color(0xFF182436)
private val Gold = Color(0xFFF5BD4F)
private val Muted = Color(0xFF91A0B5)
private val Green = Color(0xFF27C58B)
private val Red = Color(0xFFFF6877)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("market_alerts", "Market alerts", NotificationManager.IMPORTANCE_HIGH))
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        val work = PeriodicWorkRequestBuilder<PriceAlertWorker>(15, java.util.concurrent.TimeUnit.MINUTES).setConstraints(constraints).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("forex-price-alert-monitor", ExistingPeriodicWorkPolicy.KEEP, work)
        setContent { ForexApp() }
    }
}

data class Market(val symbol: String, val name: String, val note: String)
data class MarketQuote(val bid: Double, val ask: Double, val mid: Double, val marketState: String)

private suspend fun loadQuote(symbol: String): MarketQuote? = withContext(Dispatchers.IO) {
    try {
        val connection = URL("https://biquote.io/api/$symbol").openConnection()
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        val body = connection.getInputStream().bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        MarketQuote(json.optDouble("bid"), json.optDouble("ask"), json.optDouble("mid"), json.optString("marketState", "open"))
    } catch (_: Exception) { null }
}

@Composable
fun ForexApp() {
    var selectedTab by remember { mutableStateOf("Markets") }
    var selectedPair by remember { mutableStateOf("XAUUSD") }
    val markets = listOf(
        Market("XAUUSD", "Gold / US Dollar", ""),
        Market("EURUSD", "Euro / US Dollar", ""),
        Market("GBPUSD", "British Pound / US Dollar", ""),
        Market("USDJPY", "US Dollar / Japanese Yen", "")
    )
    var quotes by remember { mutableStateOf<Map<String, MarketQuote>>(emptyMap()) }
    var feedMessage by remember { mutableStateOf("Connecting to free market feed…") }
    var lastUpdated by remember { mutableStateOf("—") }

    LaunchedEffect(Unit) {
        while (true) {
            val fresh = mutableMapOf<String, MarketQuote>()
            for (market in markets) {
                val q = loadQuote(market.symbol)
                if (q != null && q.mid > 0.0) fresh[market.symbol] = q
            }
            quotes = fresh
            feedMessage = when { fresh.isEmpty() -> "Feed unavailable · retrying"; fresh.values.all { it.marketState.equals("closed", true) } -> "Market closed · showing last available prices"; else -> "Connected · indicative MT5-sourced quotes" }
            lastUpdated = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
            delay(15000)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = AppBg, surface = Panel, primary = Gold,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = AppBg,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    listOf("Markets", "Alerts", "Journal", "ICT Guide").forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    when (tab) {
                                        "Markets" -> Icons.Default.ShowChart
                                        "Alerts" -> Icons.Default.NotificationsActive
                                        "Journal" -> Icons.Default.MenuBook
                                        else -> Icons.Default.School
                                    }, contentDescription = tab
                                )
                            },
                            label = { Text(tab) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Gold,
                                selectedTextColor = Gold,
                                indicatorColor = Panel2,
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
                }
            }
        ) { padding ->
            when (selectedTab) {
                "Markets" -> MarketsScreen(
                    markets, selectedPair, { selectedPair = it }, quotes, feedMessage, lastUpdated,
                    Modifier.padding(padding)
                )
                "Alerts" -> AlertsScreen(selectedPair, quotes[selectedPair], Modifier.padding(padding))
                "Journal" -> JournalScreen(Modifier.padding(padding))
                else -> GuideScreen(Modifier.padding(padding))
            }
        }
    }
}

@Composable
fun MarketsScreen(
    markets: List<Market>,
    selectedPair: String,
    onPairSelected: (String) -> Unit,
    quotes: Map<String, MarketQuote>,
    feedMessage: String,
    lastUpdated: String,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).background(Gold, RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("F", color = AppBg, fontWeight = FontWeight.Black, fontSize = 24.sp)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("FOREX MARKET", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
                    Text("PRO", color = Gold, fontSize = 10.sp, letterSpacing = 2.sp)
                }
                Icon(Icons.Default.NotificationsNone, contentDescription = "Notifications", tint = Muted)
            }
        }
        item {
            Column(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(18.dp)
            ) {
                Text("MARKET OVERVIEW", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(10.dp))
                Text(selectedPair, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                val quote = quotes[selectedPair]
                Text(if (quote != null) String.format(java.util.Locale.US, "%.5f", quote.mid) else "Price loading…",
                    color = if (quote != null) Green else Gold, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(feedMessage, color = if (quotes.isNotEmpty()) Green else Gold, fontSize = 11.sp)
                if (quote != null) Text("Bid ${quote.bid}  ·  Ask ${quote.ask}", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(15.dp))
                TradingViewChart(selectedPair, Modifier.fillMaxWidth().height(360.dp))
                Spacer(Modifier.height(10.dp))
                Text("Live TradingView candlestick chart · Change timeframe using the chart toolbar.", color = Muted, fontSize = 10.sp)
            }
        }
        item {
            Text("WATCHLIST", color = Muted, fontSize = 11.sp, letterSpacing = 1.5.sp)
        }
        items(markets) { market ->
            Row(
                Modifier.fillMaxWidth()
                    .background(if (selectedPair == market.symbol) Panel2 else Panel, RoundedCornerShape(15.dp))
                    .clickable { onPairSelected(market.symbol) }
                    .padding(15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(38.dp).background(Color(0xFF243248), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.CurrencyExchange, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(market.symbol, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(market.name, color = Muted, fontSize = 11.sp)
                }
                val quote = quotes[market.symbol]
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (quote != null) String.format(java.util.Locale.US, "%.5f", quote.mid) else "—",
                        color = if (quote != null) Green else Muted, fontWeight = FontWeight.Bold)
                    Text(if (quote != null) "LIVE" else "NO DATA", color = Muted, fontSize = 9.sp)
                }
            }
        }
        item {
            Text("Source: biquote · Indicative quotes, not guaranteed to match Exness. Refreshes every 15 seconds. Last check: $lastUpdated",
                color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
fun TradingViewChart(symbol: String, modifier: Modifier = Modifier) {
    val tvSymbol = when (symbol) {
        "XAUUSD" -> "OANDA:XAUUSD"
        "EURUSD" -> "OANDA:EURUSD"
        "GBPUSD" -> "OANDA:GBPUSD"
        "USDJPY" -> "OANDA:USDJPY"
        else -> "OANDA:XAUUSD"
    }
    val chartHtml = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
          <style>
            html, body { margin:0; padding:0; width:100%; height:100%; background:#121b29; overflow:hidden; }
            .tradingview-widget-container { width:100%; height:100%; }
            .tradingview-widget-container__widget { width:100%; height:calc(100% - 32px); }
          </style>
        </head>
        <body>
          <div class="tradingview-widget-container">
            <div class="tradingview-widget-container__widget"></div>
            <div class="tradingview-widget-copyright"></div>
            <script type="text/javascript" src="https://s3.tradingview.com/external-embedding/embed-widget-advanced-chart.js" async>
            {
              "autosize": true,
              "symbol": "$tvSymbol",
              "interval": "5",
              "timezone": "Etc/UTC",
              "theme": "dark",
              "style": "1",
              "locale": "en",
              "allow_symbol_change": false,
              "calendar": false,
              "support_host": "https://www.tradingview.com"
            }
            </script>
          </div>
        </body>
        </html>
    """.trimIndent()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.loadsImagesAutomatically = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.allowContentAccess = true
                settings.allowFileAccess = true
                settings.setSupportZoom(false)
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                // Use a current mobile Chrome user agent so TradingView serves its supported web widget.
                settings.userAgentString = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String) {
                        super.onPageFinished(view, url)
                        view.evaluateJavascript("document.documentElement.style.background='#121b29';", null)
                    }
                }
                setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                setBackgroundColor(android.graphics.Color.rgb(18, 27, 41))
                tag = symbol
                loadDataWithBaseURL("https://www.tradingview.com/", chartHtml, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            if (webView.tag != symbol) {
                webView.tag = symbol
                webView.loadDataWithBaseURL("https://www.tradingview.com/", chartHtml, "text/html", "UTF-8", null)
            }
        }
    )
}


@Composable
fun AlertsScreen(symbol: String, quote: MarketQuote?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var obEnabled by remember { mutableStateOf(true) }
    var fvgEnabled by remember { mutableStateOf(true) }
    var liquidityEnabled by remember { mutableStateOf(true) }
    var mssEnabled by remember { mutableStateOf(false) }
    var obLow by remember { mutableStateOf("") }
    var obHigh by remember { mutableStateOf("") }
    var fvgLow by remember { mutableStateOf("") }
    var fvgHigh by remember { mutableStateOf("") }
    var liquidityLevel by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Set your levels below. Alerts work while the app is open.") }
    val tts = remember {
        TextToSpeech(context) { result ->
            if (result == TextToSpeech.SUCCESS) { /* initialized by Android */ }
        }
    }
    val tone = remember { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85) }
    val fired = remember { mutableStateMapOf<String, Boolean>() }

    fun announce(message: String) {
        tone.startTone(ToneGenerator.TONE_PROP_BEEP, 500)
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "forex-market-alert")
        val note = NotificationCompat.Builder(context, "market_alerts").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Forex Market Pro").setContentText(message).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        if (Build.VERSION.SDK_INT < 33 || androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) NotificationManagerCompat.from(context).notify(message.hashCode(), note)
        status = message
    }

    LaunchedEffect(symbol, quote?.mid, obEnabled, fvgEnabled, liquidityEnabled, obLow, obHigh, fvgLow, fvgHigh, liquidityLevel) {
        val price = quote?.mid ?: return@LaunchedEffect
        fun inRange(lowText: String, highText: String): Boolean {
            val low = lowText.toDoubleOrNull() ?: return false
            val high = highText.toDoubleOrNull() ?: return false
            return price >= minOf(low, high) && price <= maxOf(low, high)
        }
        val obHit = obEnabled && inRange(obLow, obHigh)
        val fvgHit = fvgEnabled && inRange(fvgLow, fvgHigh)
        val liq = liquidityLevel.toDoubleOrNull()
        val liqHit = liquidityEnabled && liq != null && kotlin.math.abs(price - liq) <= (kotlin.math.abs(liq) * 0.00005)
        val checks = listOf("ob" to obHit, "fvg" to fvgHit, "liq" to liqHit)
        checks.forEach { (key, hit) ->
            if (hit && fired[key] != true) {
                fired[key] = true
                val label = when (key) { "ob" -> "your marked order block"; "fvg" -> "your marked fair value gap"; else -> "your marked liquidity level" }
                announce("$symbol has reached $label.")
            } else if (!hit) fired[key] = false
        }
    }
    LaunchedEffect(symbol, obEnabled, fvgEnabled, liquidityEnabled, obLow, obHigh, fvgLow, fvgHigh, liquidityLevel) {
        context.getSharedPreferences("forex_alerts", Context.MODE_PRIVATE).edit()
            .putString("symbol", symbol)
            .putBoolean("ob_enabled", obEnabled).putString("ob_low", obLow).putString("ob_high", obHigh)
            .putBoolean("fvg_enabled", fvgEnabled).putString("fvg_low", fvgLow).putString("fvg_high", fvgHigh)
            .putBoolean("liquidity_enabled", liquidityEnabled).putString("liquidity_level", liquidityLevel)
            .apply()
    }
    DisposableEffect(Unit) {
        onDispose { tts.stop(); tts.shutdown(); tone.release() }
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("ICT SOUND ALERTS", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Selected market: $symbol", color = Gold, fontSize = 14.sp)
            Text("Current quote: " + (quote?.mid?.let { String.format(Locale.US, "%.5f", it) } ?: "Waiting for price…"), color = Muted, fontSize = 12.sp)
            Text(status, color = Green, fontSize = 12.sp)
        }
        item {
            AlertToggle("Order Block touch", obEnabled) { obEnabled = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(obLow, { obLow = it }, label = { Text("OB lower price") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(obHigh, { obHigh = it }, label = { Text("OB upper price") }, modifier = Modifier.weight(1f), singleLine = true)
            }
        }
        item {
            AlertToggle("FVG touch", fvgEnabled) { fvgEnabled = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(fvgLow, { fvgLow = it }, label = { Text("FVG lower price") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(fvgHigh, { fvgHigh = it }, label = { Text("FVG upper price") }, modifier = Modifier.weight(1f), singleLine = true)
            }
        }
        item {
            AlertToggle("Liquidity level touch", liquidityEnabled) { liquidityEnabled = it }
            OutlinedTextField(liquidityLevel, { liquidityLevel = it }, label = { Text("Liquidity price") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        }
        item {
            AlertToggle("MSS / BOS confirmation", mssEnabled, enabled = false) { mssEnabled = it }
            Text("Not active yet: true MSS/BOS alerts need reliable candle data. A price touch alone cannot confirm structure.", color = Muted, fontSize = 11.sp)
        }
        item {
            Button(onClick = { announce("$symbol Forex Market Pro sound and voice test.") }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                Text("Test sound + voice", color = AppBg, fontWeight = FontWeight.Bold)
            }
            Text("Background checks run approximately every 15 minutes when connected; instant checks run while the app is open. OB/FVG use a price range; liquidity uses a small price tolerance. These are level-touch alerts, not trade signals.", color = Muted, fontSize = 11.sp)
        }
    }
}

@Composable
fun AlertToggle(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (enabled) Color.White else Muted, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
fun JournalScreen(modifier: Modifier = Modifier) {
    var pair by remember { mutableStateOf("XAUUSD") }
    var direction by remember { mutableStateOf("Buy") }
    var entry by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("TRADING JOURNAL", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("Record your setups and review your discipline.", color = Muted, fontSize = 13.sp)
        OutlinedTextField(pair, { pair = it }, label = { Text("Pair (e.g. XAUUSD)") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Buy", "Sell").forEach {
                FilterChip(selected = direction == it, onClick = { direction = it }, label = { Text(it) })
            }
        }
        OutlinedTextField(entry, { entry = it }, label = { Text("Entry price") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(result, { result = it }, label = { Text("Trade result (e.g. +2R, -1R)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(notes, { notes = it }, label = { Text("Setup notes: sweep, MSS, FVG...") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        Button(onClick = { saved = true }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
            Text("Save journal entry", color = AppBg, fontWeight = FontWeight.Bold)
        }
        if (saved) Text("Entry noted on this screen. Persistent journal storage is coming next.", color = Green, fontSize = 12.sp)
    }
}

@Composable
fun GuideScreen(modifier: Modifier = Modifier) {
    val topics = listOf(
        "Liquidity sweep" to "Price takes liquidity above a high or below a low before showing a possible reversal.",
        "MSS / BOS" to "A market structure shift or break of structure helps confirm a change in short-term direction.",
        "Fair Value Gap (FVG)" to "An imbalance between candles that price may revisit.",
        "Your workflow" to "Use the 1H chart for context and key zones. Drop to 5M and wait for a sweep, then confirmation through MSS/BOS and an FVG."
    )
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("ICT PLAYBOOK", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("A quick reference for your trading process.", color = Muted, fontSize = 13.sp)
        }
        items(topics) { (title, description) ->
            Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text(title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(7.dp))
                Text(description, color = Color(0xFFD4DCE8), fontSize = 13.sp, lineHeight = 19.sp)
            }
        }
        item {
            Text("Educational reference only. It is not a trade signal or a promise of results.", color = Muted, fontSize = 11.sp)
        }
    }
}
