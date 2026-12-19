package com.melyvn.forexpro

import android.os.Bundle
import androidx.activity.ComponentActivity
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
                    listOf("Markets", "Journal", "ICT Guide").forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = {
                                Icon(
                                    when (tab) {
                                        "Markets" -> Icons.Default.ShowChart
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
                    Text("M", color = AppBg, fontWeight = FontWeight.Black, fontSize = 24.sp)
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text("MELYVN", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
                    Text("FOREX PRO", color = Gold, fontSize = 10.sp, letterSpacing = 2.sp)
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
    val html = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
          <style>
            html, body { margin:0; padding:0; width:100%; height:100%; background:#121B29; overflow:hidden; }
            .tradingview-widget-container { width:100%; height:100%; }
            .tradingview-widget-container__widget { width:100%; height:calc(100% - 32px); }
          </style>
        </head>
        <body>
          <div class="tradingview-widget-container">
            <div class="tradingview-widget-container__widget"></div>
            <div class="tradingview-widget-copyright">
              <a href="https://www.tradingview.com/" rel="noopener" target="_blank">Chart by TradingView</a>
            </div>
            <script type="text/javascript" src="https://s3.tradingview.com/external-embedding/embed-widget-advanced-chart.js" async>
            {
              "autosize": true,
              "symbol": "$tvSymbol",
              "interval": "5",
              "timezone": "Etc/UTC",
              "theme": "dark",
              "style": "1",
              "locale": "en",
              "withdateranges": true,
              "hide_side_toolbar": false,
              "allow_symbol_change": false,
              "save_image": false,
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
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                setBackgroundColor(android.graphics.Color.rgb(18, 27, 41))
                loadDataWithBaseURL("https://www.tradingview.com", html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            // Recreate the embedded chart only when the selected market changes.
            webView.tag = symbol
            if (webView.url == null || webView.tag != symbol) {
                webView.loadDataWithBaseURL("https://www.tradingview.com", html, "text/html", "UTF-8", null)
            }
        }
    )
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
