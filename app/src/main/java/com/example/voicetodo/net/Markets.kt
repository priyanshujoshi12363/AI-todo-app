package com.example.voicetodo.net

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

data class Candle(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double, val volume: Double)

enum class Frame(val label: String, val delta: String, val seconds: Long, val yahooRange: String, val yahooInterval: String) {
    M1("1m", "1m", 60, "1d", "1m"), M5("5m", "5m", 300, "5d", "5m"), M15("15m", "15m", 900, "1mo", "15m"),
    H1("1h", "1h", 3600, "6mo", "60m"), H4("4h", "4h", 14_400, "1y", "60m"),
    D1("1D", "1d", 86_400, "5y", "1d"), W1("1W", "1w", 604_800, "10y", "1wk")
}

/**
 * Prices without an API key. Symbols starting with "D:" are Delta Exchange perpetuals (live, 24/7);
 * everything else is a Yahoo Finance symbol (indices and stocks, possibly delayed).
 */
object Markets {
    data class Quote(val prices: List<Double>, val changePct: Double) { val last get() = prices.last() }
    data class Board(val quotes: Map<String, Quote>, val at: Long, val stale: Boolean)
    data class Stats(val high: Double, val low: Double, val changePct: Double, val funding: Double?, val openInterestUsd: Double?, val turnoverUsd: Double?)
    data class Hit(val symbol: String, val name: String, val exchange: String)

    private const val DELTA = "https://api.india.delta.exchange/v2"
    private const val YAHOO = "https://query1.finance.yahoo.com"
    private const val PAGE = 1000

    fun isDelta(symbol: String) = symbol.startsWith("D:")
    private fun now() = System.currentTimeMillis() / 1000

    // --- list ---

    suspend fun board(context: Context, symbols: List<String>, force: Boolean): Board = coroutineScope {
        val (delta, yahoo) = symbols.partition(::isDelta)
        val a = delta.map { s -> async { runCatching { deltaQuote(context, s, force) }.getOrNull()?.let { Triple(mapOf(s to it.first), it.second.at, it.second.stale) } } }
        val b = yahoo.chunked(15).map { part -> async { runCatching { yahooQuotes(context, part, force) }.getOrNull() } }
        val parts = (a + b).awaitAll().filterNotNull()
        if (parts.isEmpty()) throw IOException("offline")
        Board(parts.flatMap { it.first.entries }.associate { it.key to it.value }, parts.minOf { it.second }, parts.any { it.third })
    }

    private suspend fun deltaQuote(context: Context, symbol: String, force: Boolean): Pair<Quote, Fetched> {
        val end = now()
        val r = Net.get(context, deltaUrl(symbol, "30m", end - 86_400, end), 20_000, force, key = "board:$symbol")
        val c = parseDelta(r.text)
        if (c.isEmpty()) throw IOException("No data")
        return Quote(c.map { it.close }, pct(c.first().open, c.last().close)) to r
    }

    private suspend fun yahooQuotes(context: Context, symbols: List<String>, force: Boolean): Triple<Map<String, Quote>, Long, Boolean> {
        val r = Net.get(context, "$YAHOO/v8/finance/spark?symbols=${symbols.joinToString(",") { Uri.encode(it) }}&range=1d&interval=15m", 60_000, force)
        val json = JSONObject(r.text)
        val out = symbols.mapNotNull { s ->
            val o = json.optJSONObject(s) ?: return@mapNotNull null
            val close = o.optJSONArray("close") ?: return@mapNotNull null
            val p = (0 until close.length()).filter { !close.isNull(it) }.map(close::getDouble)
            if (p.isEmpty()) null else s to Quote(p, pct(o.optDouble("chartPreviousClose", p.first()), p.last()))
        }.toMap()
        return Triple(out, r.at, r.stale)
    }

    fun pct(from: Double, to: Double) = if (from == 0.0 || from.isNaN()) 0.0 else (to - from) / from * 100

    // --- candles, oldest first ---

    suspend fun candles(context: Context, symbol: String, frame: Frame): Pair<List<Candle>, Boolean> {
        val end = now()
        val url = if (isDelta(symbol)) deltaUrl(symbol, frame.delta, end - frame.seconds * PAGE, end)
        else "$YAHOO/v8/finance/chart/${Uri.encode(symbol)}?range=${frame.yahooRange}&interval=${frame.yahooInterval}"
        val r = Net.get(context, url, 5_000, key = "candles:$symbol:${frame.name}")
        val list = if (isDelta(symbol)) parseDelta(r.text) else parseYahoo(r.text).let { if (frame == Frame.H4) group(it, frame.seconds) else it }
        if (list.isEmpty()) throw IOException("No data")
        return list to r.stale
    }

    /** The page before [before]; empty when history runs out. Yahoo sends all it has the first time. */
    suspend fun older(symbol: String, frame: Frame, before: Long): List<Candle> =
        if (!isDelta(symbol)) emptyList()
        else parseDelta(Net.live(deltaUrl(symbol, frame.delta, before - frame.seconds * PAGE, before - 1))).filter { it.time < before }

    /** Just the newest candles, for live updates. */
    suspend fun latest(symbol: String, frame: Frame): List<Candle> {
        val end = now()
        return parseDelta(Net.live(deltaUrl(symbol, frame.delta, end - frame.seconds * 3, end)))
    }

    suspend fun stats(symbol: String): Stats {
        val o = JSONObject(Net.live("$DELTA/tickers/${symbol.drop(2)}")).getJSONObject("result")
        fun num(k: String) = o.optDouble(k).takeUnless(Double::isNaN)
        return Stats(num("high") ?: 0.0, num("low") ?: 0.0, num("ltp_change_24h") ?: 0.0, num("funding_rate"), num("oi_value_usd"), num("turnover_usd"))
    }

    private fun deltaUrl(symbol: String, resolution: String, start: Long, end: Long) =
        "$DELTA/history/candles?resolution=$resolution&symbol=${Uri.encode(symbol.drop(2))}&start=$start&end=$end"

    private fun parseDelta(text: String): List<Candle> {
        val a = JSONObject(text).optJSONArray("result") ?: return emptyList()
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Candle(o.getLong("time"), o.getDouble("open"), o.getDouble("high"), o.getDouble("low"), o.getDouble("close"), o.optDouble("volume", 0.0))
        }.sortedBy { it.time }
    }

    private fun parseYahoo(text: String): List<Candle> {
        val r = JSONObject(text).getJSONObject("chart").optJSONArray("result")?.optJSONObject(0) ?: return emptyList()
        val t = r.optJSONArray("timestamp") ?: return emptyList()
        val q = r.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
        fun col(k: String): JSONArray = q.optJSONArray(k) ?: JSONArray()
        val o = col("open"); val h = col("high"); val l = col("low"); val c = col("close"); val v = col("volume")
        return (0 until t.length()).filter { !o.isNull(it) && !h.isNull(it) && !l.isNull(it) && !c.isNull(it) }
            .map { Candle(t.getLong(it), o.getDouble(it), h.getDouble(it), l.getDouble(it), c.getDouble(it), v.optDouble(it, 0.0).let { x -> if (x.isNaN()) 0.0 else x }) }
    }

    internal fun group(list: List<Candle>, seconds: Long): List<Candle> = list.groupBy { it.time / seconds }.values.map { g ->
        Candle(g.first().time, g.first().open, g.maxOf { it.high }, g.minOf { it.low }, g.last().close, g.sumOf { it.volume })
    }

    // --- search ---

    suspend fun search(context: Context, q: String): List<Hit> = coroutineScope {
        val delta = async { runCatching { deltaSearch(context, q) } }
        val yahoo = async { runCatching { yahooSearch(context, q) } }
        val d = delta.await(); val y = yahoo.await()
        if (d.isFailure && y.isFailure) throw IOException("offline")
        d.getOrDefault(emptyList()) + y.getOrDefault(emptyList())
    }

    private suspend fun deltaSearch(context: Context, q: String): List<Hit> {
        val a = JSONObject(Net.get(context, "$DELTA/tickers?contract_types=perpetual_futures", 6 * 3_600_000L).text).getJSONArray("result")
        return (0 until a.length()).map(a::getJSONObject)
            .map { Hit("D:" + it.getString("symbol"), it.optString("description").removeSuffix(" Perpetual"), "Delta Exchange") }
            .filter { it.symbol.drop(2).startsWith(q, true) || it.name.contains(q, true) }.take(6)
    }

    private suspend fun yahooSearch(context: Context, q: String): List<Hit> {
        val a = JSONObject(Net.get(context, "$YAHOO/v1/finance/search?q=${Uri.encode(q)}&quotesCount=8&newsCount=0", 3_600_000L).text).optJSONArray("quotes") ?: return emptyList()
        return (0 until a.length()).map(a::getJSONObject).filter { it.optString("symbol").isNotEmpty() }
            .map { Hit(it.getString("symbol"), it.optString("shortname").ifBlank { it.optString("longname").ifBlank { it.getString("symbol") } }, it.optString("exchDisp")) }
    }
}
