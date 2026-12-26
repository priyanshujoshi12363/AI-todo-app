package com.example.voicetodo.net

import android.content.Context
import android.net.Uri
import android.text.Html
import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private const val MIN = 60_000L

/** Prices, from Yahoo Finance's public chart feed. No key; quotes can be delayed. */
object Markets {
    data class Series(val times: List<Long>, val prices: List<Double>, val previousClose: Double?) {
        val last get() = prices.last()
        /** Change over the series, measured from the previous close where there is one. */
        val changePct: Double get() { val from = previousClose ?: prices.first(); return if (from == 0.0) 0.0 else (last - from) / from * 100 }
    }
    data class Board(val quotes: Map<String, Series>, val at: Long, val stale: Boolean)
    data class Chart(val series: Series, val currency: String, val at: Long, val stale: Boolean)

    enum class Range(val label: String, val range: String, val interval: String) {
        DAY("1D", "1d", "5m"), WEEK("1W", "5d", "30m"), MONTH("1M", "1mo", "1d"), YEAR("1Y", "1y", "1d"), FIVE("5Y", "5y", "1wk")
    }

    private const val BASE = "https://query1.finance.yahoo.com"

    suspend fun board(context: Context, symbols: List<String>, force: Boolean): Board {
        val out = HashMap<String, Series>(); var at = Long.MAX_VALUE; var stale = false
        symbols.chunked(15).forEach { part ->
            val r = Net.get(context, "$BASE/v8/finance/spark?symbols=${part.joinToString(",") { Uri.encode(it) }}&range=1d&interval=15m", 2 * MIN, force)
            val json = JSONObject(r.text)
            part.forEach { s ->
                json.optJSONObject(s)?.let { o ->
                    series(o.optJSONArray("timestamp"), o.optJSONArray("close"), o.optDouble("chartPreviousClose").takeUnless(Double::isNaN))
                }?.let { out[s] = it }
            }
            at = minOf(at, r.at); stale = stale || r.stale
        }
        return Board(out, at, stale)
    }

    suspend fun chart(context: Context, symbol: String, range: Range): Chart {
        val r = Net.get(context, "$BASE/v8/finance/chart/${Uri.encode(symbol)}?range=${range.range}&interval=${range.interval}", 2 * MIN)
        val o = JSONObject(r.text).getJSONObject("chart").optJSONArray("result")?.optJSONObject(0) ?: throw IOException("No data")
        val close = o.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close")
        val meta = o.getJSONObject("meta")
        val prev = if (range == Range.DAY) meta.optDouble("chartPreviousClose").takeUnless(Double::isNaN) else null
        return Chart(series(o.optJSONArray("timestamp"), close, prev) ?: throw IOException("No data"), meta.optString("currency"), r.at, r.stale)
    }

    private fun series(times: JSONArray?, close: JSONArray?, prev: Double?): Series? {
        if (times == null || close == null) return null
        val t = ArrayList<Long>(); val p = ArrayList<Double>()
        for (i in 0 until minOf(times.length(), close.length())) if (!close.isNull(i)) { t += times.getLong(i) * 1000; p += close.getDouble(i) }
        return if (p.isEmpty()) null else Series(t, p, prev)
    }

    data class Hit(val symbol: String, val name: String, val exchange: String)

    suspend fun search(context: Context, q: String): List<Hit> {
        val arr = JSONObject(Net.get(context, "$BASE/v1/finance/search?q=${Uri.encode(q)}&quotesCount=10&newsCount=0", 60 * MIN).text).optJSONArray("quotes") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i); val s = o.optString("symbol")
            if (s.isEmpty()) null else Hit(s, o.optString("shortname").ifBlank { o.optString("longname").ifBlank { s } }, o.optString("exchDisp"))
        }
    }
}

/** Headlines, from Google News RSS. */
object News {
    data class Story(val title: String, val source: String, val link: String, val at: Long)
    data class Page(val stories: List<Story>, val at: Long, val stale: Boolean)

    suspend fun load(context: Context, query: String, force: Boolean): Page {
        val r = Net.get(context, "https://news.google.com/rss/search?q=${Uri.encode("$query when:3d")}&hl=en-IN&gl=IN&ceid=IN:en", 15 * MIN, force)
        val stories = parse(r.text, "item") { f ->
            val source = f["source"].orEmpty()
            Story(
                Html.fromHtml(f["title"].orEmpty(), Html.FROM_HTML_MODE_LEGACY).toString().removeSuffix(" - $source"), source, f["link"].orEmpty(),
                runCatching { ZonedDateTime.parse(f["pubDate"], DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrDefault(0)
            )
        }.filter { it.link.startsWith("https://") && it.title.isNotBlank() }.sortedByDescending { it.at }.distinctBy { it.title }.take(50)
        return Page(stories, r.at, r.stale)
    }
}

/** Latest uploads, from YouTube's channel feeds. */
object YouTube {
    data class Video(val id: String, val title: String, val channel: String, val at: Long, val short: Boolean) {
        val thumb get() = "https://i.ytimg.com/vi/$id/mqdefault.jpg"
    }
    private val ID = Regex("UC[\\w-]{22}")

    suspend fun uploads(context: Context, channelId: String, name: String, force: Boolean): List<Video> {
        val r = Net.get(context, "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId", 60 * MIN, force)
        val all = parse(r.text, "entry") { f ->
            Video(f["videoId"].orEmpty(), f["title"].orEmpty(), name, runCatching { Instant.parse(f["published"].orEmpty().replace("+00:00", "Z")).toEpochMilli() }.getOrDefault(0), "/shorts/" in f["href"].orEmpty())
        }.filter { it.id.matches(Regex("[\\w-]{11}")) }
        // Full videos only, unless a channel posts nothing but Shorts.
        return all.filter { !it.short }.ifEmpty { all }
    }

    /** Accepts a channel link, an @handle or a raw channel ID. Returns (id, name). */
    suspend fun findChannel(context: Context, input: String): Pair<String, String> {
        val s = input.trim()
        val path = when {
            ID.matches(s) -> "channel/$s"
            "youtube.com/" in s -> s.substringAfter("youtube.com/").substringBefore("?").trimEnd('/')
            else -> "@" + s.removePrefix("@").replace(" ", "")
        }
        val html = Net.get(context, "https://www.youtube.com/$path", 60 * MIN).text
        val id = Regex("youtube\\.com/channel/(UC[\\w-]{22})").find(html)?.groupValues?.get(1) ?: throw IOException("Channel not found")
        val name = Regex("<meta property=\"og:title\" content=\"([^\"]+)").find(html)?.groupValues?.get(1) ?: s
        return id to Html.fromHtml(name, Html.FROM_HTML_MODE_LEGACY).toString()
    }
}

/** Collects the text of each direct field inside every [element], keyed by local name. */
private fun <T> parse(xml: String, element: String, make: (Map<String, String>) -> T): List<T> {
    val out = ArrayList<T>()
    val x = Xml.newPullParser().apply { setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true); setInput(StringReader(xml)) }
    var fields: HashMap<String, String>? = null
    var field: String? = null
    while (x.eventType != XmlPullParser.END_DOCUMENT) {
        when (x.eventType) {
            XmlPullParser.START_TAG -> if (x.name == element) fields = HashMap() else if (fields != null) {
                field = x.name
                x.getAttributeValue(null, "href")?.let { fields!!.putIfAbsent("href", it) }
            }
            XmlPullParser.TEXT -> field?.let { f -> if (!x.isWhitespace) fields?.putIfAbsent(f, x.text.trim()) }
            XmlPullParser.END_TAG -> { if (x.name == element) { fields?.let { out += make(it) }; fields = null }; field = null }
        }
        x.next()
    }
    return out
}
