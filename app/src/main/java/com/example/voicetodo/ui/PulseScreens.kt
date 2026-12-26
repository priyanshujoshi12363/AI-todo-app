package com.example.voicetodo.ui

import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.voicetodo.net.Frame
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.net.Markets
import com.example.voicetodo.net.News
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun ago(ms: Long): String {
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when { m < 1 -> "just now"; m < 60 -> "$m min ago"; m < 1440 -> "${m / 60} h ago"; m < 1440 * 60 -> "${m / 1440} d ago"; else -> "${m / 43200} months ago" }
}

private fun number(v: Double, digits: Int): String =
    NumberFormat.getNumberInstance(Locale("en", "IN")).apply { minimumFractionDigits = digits; maximumFractionDigits = digits }.format(v)

private fun price(v: Double, symbol: String): String {
    val digits = digitsFor(v)
    val unit = when {
        symbol.startsWith("^") -> ""                                    // an index has points, not a currency
        symbol == "INR=X" || symbol.endsWith(".NS") || symbol.endsWith(".BO") || symbol.endsWith("-INR") -> "₹"
        symbol.startsWith("D:") || symbol.endsWith("-USD") || symbol.endsWith("=F") || '.' !in symbol -> "$"
        else -> ""
    }
    return if (unit == "$") "$" + NumberFormat.getNumberInstance(Locale.US).apply { minimumFractionDigits = digits; maximumFractionDigits = digits }.format(v) else unit + number(v, digits)
}

private const val GRAMS_PER_OUNCE = 31.1034768

@Composable
private fun Change(pct: Double) = Text(
    (if (pct >= 0) "▲ " else "▼ ") + "%.2f%%".format(Locale.ENGLISH, kotlin.math.abs(pct)),
    style = MaterialTheme.typography.labelMedium,
    color = if (pct >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
)

@Composable
fun LoadError(text: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Quiet(text, align = TextAlign.Center)
        FilledTonalButton(onRetry) { Text("Try again") }
    }
}

@Composable
fun MarketsScreen(vm: FeedsViewModel, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val list by vm.prefs.watchlist.collectAsStateWithLifecycle()
    BackHandler(open != null) { open = null }
    AnimatedContent(open, modifier, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "market") { symbol ->
        if (symbol == null) MarketList(vm, list) { open = it }
        else MarketDetail(vm, symbol, list.find { it.first == symbol }?.second ?: symbol) { open = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MarketList(vm: FeedsViewModel, list: List<Pair<String, String>>, onOpen: (String) -> Unit) {
    val state = vm.board
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { vm.loadBoard(); delay(30_000) } }
    PullToRefreshBox(state.busy && state.data != null, { vm.loadBoard(force = true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val b = state.data
            if (b == null) item {
                if (state.failed) LoadError("Can't reach the market feed. Check your connection.") { vm.loadBoard(force = true) }
                else Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                item {
                    Quiet((if (state.failed || b.stale) "Offline. Showing prices from " else "Updated ") + ago(b.at) + ". Coins and metals from Delta Exchange, stocks from Yahoo.")
                }
                items(list, key = { it.first }) { (symbol, name) ->
                    val q = b.quotes[symbol]
                    Panel(Modifier.animateItem(), onClick = { onOpen(symbol) }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1.2f)) {
                                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val rupee = b.quotes["INR=X"]?.last
                                if (symbol == "D:XAUTUSD" && q != null && rupee != null) Text(
                                    "₹${number(q.last * rupee / GRAMS_PER_OUNCE * 10, 0)} per 10 g",
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (q == null) Quiet("No data") else {
                                Spark(q.prices, if (q.changePct >= 0) Color.White else MaterialTheme.colorScheme.error, Modifier.weight(0.8f).height(34.dp).padding(horizontal = 10.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(price(q.last, symbol), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                                    Change(q.changePct)
                                }
                            }
                        }
                    }
                }
                item {
                    FilledTonalButton({ adding = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("  Add a coin or stock") }
                    Quiet("Gold follows Tether Gold on Delta, which tracks one ounce. The rupee price is converted from it; shop prices add import duty, GST and making charges.", Modifier.padding(top = 12.dp))
                }
            }
        }
    }
    if (adding) {
        var q by remember { mutableStateOf("") }
        var hits by remember { mutableStateOf<List<Markets.Hit>?>(emptyList()) }
        LaunchedEffect(q) { if (q.length >= 2) { delay(350); hits = vm.searchSymbols(q) } else hits = emptyList() }
        Sheet("Add to markets", { adding = false }) {
            Field(q, { q = it }, "Search", placeholder = "Reliance, Tesla, Cardano")
            if (hits == null) Quiet("Search needs a connection.")
            else if (q.length >= 2 && hits!!.isEmpty()) Quiet("Nothing found yet.")
            hits.orEmpty().forEach { h ->
                Column(Modifier.fillMaxWidth().clickable { vm.addSymbol(h); adding = false }.padding(vertical = 8.dp)) {
                    Text(h.name, style = MaterialTheme.typography.titleMedium); Quiet("${h.symbol.removePrefix("D:")}  ${h.exchange}")
                }
            }
        }
    }
}

@Composable
private fun MarketDetail(vm: FeedsViewModel, symbol: String, name: String, onBack: () -> Unit) {
    val chart: ChartViewModel = viewModel()
    val density = LocalDensity.current
    val state = remember(symbol, chart.frame) { ChartState(with(density) { 8.dp.toPx() }) }
    var showEma by rememberSaveable { mutableStateOf(true) }
    var asLine by rememberSaveable { mutableStateOf(false) }
    var full by rememberSaveable { mutableStateOf(false) }
    // Polls only while this screen is actually visible.
    LifecycleStartEffect(symbol) {
        chart.open(symbol, chart.frame)
        onStopOrDispose { chart.close() }
    }

    val body: @Composable (Modifier, Boolean) -> Unit = { m, wide ->
        Column(m) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ if (wide) full = false else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, if (wide) "Leave full screen" else "Back to markets") }
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (Markets.isDelta(symbol)) "${symbol.drop(2)} perpetual, Delta" + (if (chart.live) "  ·  Live" else "") else "Yahoo, can be delayed",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (wide) FrameRow(chart, symbol)
                IconButton({ full = !full }) { Icon(if (wide) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, if (wide) "Leave full screen" else "Full screen") }
            }
            val data = chart.candles
            when {
                data.isEmpty() && chart.failed -> LoadError("Can't load this chart right now.") { chart.open(symbol, chart.frame) }
                data.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> {
                    val c = state.picked?.let(data::getOrNull) ?: data.last()
                    if (!wide) {
                        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(price(data.last().close, symbol), style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"))
                            chart.stats?.let { Change(it.changePct); Quiet("24h") }
                        }
                        chart.stats?.let { s ->
                            Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Stat("24h high", price(s.high, symbol)); Stat("24h low", price(s.low, symbol))
                                s.turnoverUsd?.let { Stat("24h volume", compact(it)) }
                                s.openInterestUsd?.let { Stat("Open interest", compact(it)) }
                            }
                        }
                        FrameRow(chart, symbol, Modifier.padding(horizontal = 12.dp))
                    }
                    Text(
                        "O ${bare(c.open)}  H ${bare(c.high)}  L ${bare(c.low)}  C ${bare(c.close)}  " + "%+.2f%%".format(Locale.ENGLISH, Markets.pct(c.open, c.close)),
                        Modifier.padding(16.dp, 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        color = if (c.close >= c.open) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
                    )
                    CandleChart(data, chart.frame, state, showEma, asLine, ::bare, chart::loadOlder, Modifier.fillMaxWidth().weight(1f))
                    if (!wide) Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pill(if (asLine) "Line" else "Candles", false) { asLine = !asLine }
                        Pill("EMA 20, 50", showEma) { showEma = !showEma }
                        Spacer(Modifier.weight(1f))
                        TextButton({ vm.removeSymbol(symbol); onBack() }) { Text("Remove") }
                    }
                }
            }
        }
    }
    if (!full) body(Modifier.fillMaxSize(), false)
    else FullScreen({ full = false }) { body(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout), true) }
}

@Composable
private fun FrameRow(chart: ChartViewModel, symbol: String, modifier: Modifier = Modifier) {
    Row(modifier) {
        Frame.entries.forEach { f ->
            val on = f == chart.frame
            Box(
                Modifier.height(44.dp).widthIn(min = 44.dp).clip(RoundedCornerShape(10.dp)).selectable(on, role = Role.Tab) { chart.open(symbol, f) }.padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) { Text(f.label, style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline) }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) = Column {
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, style = MaterialTheme.typography.labelMedium)
}

private fun compact(v: Double) = "$" + when {
    v >= 1e9 -> "%.2fB".format(Locale.ENGLISH, v / 1e9); v >= 1e6 -> "%.1fM".format(Locale.ENGLISH, v / 1e6); else -> "%.0fK".format(Locale.ENGLISH, v / 1e3)
}

private fun digitsFor(v: Double) = if (v >= 10_000) 0 else if (v >= 1_000) 1 else if (v >= 1) 2 else if (v >= .01) 4 else 7
private fun bare(v: Double) = "%,.${digitsFor(kotlin.math.abs(v))}f".format(Locale.US, v)

/** Tiny trend line for the list. */
@Composable
private fun Spark(values: List<Double>, color: Color, modifier: Modifier) = Canvas(modifier) {
    if (values.size < 2) return@Canvas
    val lo = values.min(); val span = (values.max() - lo).takeIf { it > 0 } ?: 1.0
    val w = 1.5.dp.toPx()
    val line = Path()
    values.forEachIndexed { i, v ->
        val x = size.width * i / (values.size - 1); val y = (size.height - w * 2) * (1 - ((v - lo) / span).toFloat()) + w
        if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
    }
    drawPath(line, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(vm: FeedsViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val topics by vm.prefs.newsTopics.collectAsStateWithLifecycle()
    var picked by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    val topic = topics.find { it.first == picked } ?: topics.firstOrNull()
    val state = topic?.let { vm.news[it.second] } ?: Load()
    LaunchedEffect(topic) { topic?.let { vm.loadNews(it.second) } }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Pills(topics, topic, { it?.first.orEmpty() }, Modifier.weight(1f)) { picked = it?.first.orEmpty() }
            TextButton({ editing = true }) { Text("Edit") }
        }
        if (topic != null) PullToRefreshBox(state.busy && state.data != null, { vm.loadNews(topic.second, force = true) }) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp)) {
                val page = state.data
                when {
                    page == null && state.failed -> item { LoadError("Can't load news. Check your connection.") { vm.loadNews(topic.second, force = true) } }
                    page == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
                    page.stories.isEmpty() -> item { Quiet("No stories in the last 3 days.", Modifier.padding(vertical = 24.dp)) }
                    else -> {
                        if (page.stale || state.failed) item { Quiet("Offline. Stories from ${ago(page.at)}.", Modifier.padding(vertical = 6.dp)) }
                        items(page.stories, key = { it.link }) { s -> StoryRow(s) { openLink(context, s.link) } }
                    }
                }
            }
        }
    }
    if (editing) {
        var name by remember { mutableStateOf("") }
        Sheet("News topics", { editing = false }) {
            topics.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t.first, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton({ vm.prefs.setNewsTopics(topics - t) }, enabled = topics.size > 1) { Text("Remove") }
                }
            }
            Field(name, { name = it }, "New topic", placeholder = "SpaceX")
            SaveRow(name.isNotBlank() && topics.none { it.first.equals(name.trim(), true) }, null) {
                val n = name.trim(); vm.prefs.setNewsTopics(topics + (n to n)); picked = n; editing = false
            }
        }
    }
}

@Composable
private fun StoryRow(s: News.Story, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(top = 14.dp)) {
        Text(s.title, style = MaterialTheme.typography.titleMedium)
        Quiet("${s.source}  ·  ${ago(s.at)}", Modifier.padding(top = 4.dp, bottom = 14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
