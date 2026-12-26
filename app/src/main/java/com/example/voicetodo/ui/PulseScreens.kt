package com.example.voicetodo.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.net.Markets
import com.example.voicetodo.net.News
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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
    val digits = if (v >= 10_000) 0 else if (v >= 1) 2 else 4
    val unit = when {
        symbol.startsWith("^") -> ""                                    // an index has points, not a currency
        symbol == "INR=X" || symbol.endsWith(".NS") || symbol.endsWith(".BO") || symbol.endsWith("-INR") -> "₹"
        symbol.endsWith("-USD") || symbol.endsWith("=F") || '.' !in symbol -> "$"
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
    LaunchedEffect(Unit) { while (true) { vm.loadBoard(); delay(120_000) } }
    PullToRefreshBox(state.busy && state.data != null, { vm.loadBoard(force = true) }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val b = state.data
            if (b == null) item {
                if (state.failed) LoadError("Can't reach the market feed. Check your connection.") { vm.loadBoard(force = true) }
                else Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                item {
                    Quiet((if (state.failed || b.stale) "Offline. Showing prices from " else "Updated ") + ago(b.at) + ". Quotes can be delayed.")
                }
                items(list, key = { it.first }) { (symbol, name) ->
                    val q = b.quotes[symbol]
                    Panel(Modifier.animateItem(), onClick = { onOpen(symbol) }, padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1.2f)) {
                                Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val rupee = b.quotes["INR=X"]?.last
                                if (symbol == "GC=F" && q != null && rupee != null) Text(
                                    "₹${number(q.last * rupee / GRAMS_PER_OUNCE * 10, 0)} per 10 g",
                                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (q == null) Quiet("No data") else {
                                LineChart(q.prices, if (q.changePct >= 0) Color.White else MaterialTheme.colorScheme.error, Modifier.weight(0.8f).height(34.dp).padding(horizontal = 10.dp), thin = true)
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
                    Quiet("Rupee gold is the world price converted. Shop prices add import duty, GST and making charges.", Modifier.padding(top = 12.dp))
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
                    Text(h.name, style = MaterialTheme.typography.titleMedium); Quiet("${h.symbol}  ${h.exchange}")
                }
            }
        }
    }
}

@Composable
private fun MarketDetail(vm: FeedsViewModel, symbol: String, name: String, onBack: () -> Unit) {
    var range by rememberSaveable { mutableStateOf(Markets.Range.MONTH) }
    var scrub by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(symbol, range) { scrub = null; vm.loadChart(symbol, range) }
    DisposableEffect(Unit) { onDispose { vm.closeChart() } }
    val state = vm.chart
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to markets") }
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton({ vm.removeSymbol(symbol); onBack() }) { Text("Remove") }
        }
        val c = state.data
        if (c == null) {
            if (state.failed) LoadError("Can't load this chart right now.") { vm.loadChart(symbol, range) }
            else Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            val s = c.series
            val i = scrub?.coerceIn(s.prices.indices)
            Text(price(s.prices[i ?: s.prices.lastIndex], symbol), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.displayMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val from = s.previousClose ?: s.prices.first()
                Change(if (i == null) s.changePct else if (from == 0.0) 0.0 else (s.prices[i] - from) / from * 100)
                val pattern = if (range == Markets.Range.DAY || range == Markets.Range.WEEK) "d MMM, h:mm a" else "d MMM yyyy"
                Quiet(if (i != null) Instant.ofEpochMilli(s.times[i]).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
                    else (if (c.stale) "Offline, from " else "Updated ") + ago(c.at))
            }
            LineChart(
                s.prices, if (s.changePct >= 0) Color.White else MaterialTheme.colorScheme.error,
                Modifier.fillMaxWidth().height(260.dp).padding(vertical = 16.dp), scrub = i, onScrub = { scrub = it }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Quiet("Low ${price(s.prices.min(), symbol)}"); Quiet("High ${price(s.prices.max(), symbol)}")
            }
        }
        Pills(Markets.Range.entries, range, { it.label }, Modifier.padding(top = 16.dp)) { range = it }
    }
}

/** Line with a soft fill. Drag across it to read any point. */
@Composable
private fun LineChart(
    values: List<Double>, color: Color, modifier: Modifier, thin: Boolean = false, scrub: Int? = null, onScrub: ((Int?) -> Unit)? = null
) {
    val reveal = remember(values) { Animatable(if (thin) 1f else 0f) }
    LaunchedEffect(values) { reveal.animateTo(1f, tween(600)) }
    val haptics = LocalHapticFeedback.current
    val guide = MaterialTheme.colorScheme.outline
    val touch = if (onScrub == null) Modifier else Modifier.pointerInput(values) {
        fun index(x: Float) = (x / size.width * (values.size - 1)).let(Math::round).coerceIn(values.indices)
        awaitEachGesture {
            val down = awaitFirstDown()
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onScrub(index(down.position.x))
            horizontalDrag(down.id) { onScrub(index(it.position.x)); it.consume() }
            onScrub(null)
        }
    }
    Canvas(modifier.then(touch)) {
        if (values.size < 2) return@Canvas
        val lo = values.min(); val span = (values.max() - lo).takeIf { it > 0 } ?: 1.0
        val w = (if (thin) 1.5.dp else 2.5.dp).toPx()
        fun p(i: Int) = Offset(size.width * i / (values.size - 1), (size.height - w * 2) * (1 - ((values[i] - lo) / span).toFloat()) + w)
        val line = Path().apply { moveTo(p(0).x, p(0).y); for (i in 1..values.lastIndex) lineTo(p(i).x, p(i).y) }
        clipRect(right = size.width * reveal.value) {
            if (!thin) drawPath(
                Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() },
                Brush.verticalGradient(listOf(color.copy(alpha = .18f), Color.Transparent))
            )
            drawPath(line, color, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        if (scrub != null) {
            val o = p(scrub)
            drawLine(guide, Offset(o.x, 0f), Offset(o.x, size.height), 1.dp.toPx())
            drawCircle(color, 6.dp.toPx(), o)
        }
    }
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
