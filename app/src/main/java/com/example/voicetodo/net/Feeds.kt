package com.example.voicetodo.net

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import android.content.Context
import android.net.Uri
import android.text.Html
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.io.StringReader
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private const val MIN = 60_000L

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

    /** Results of YouTube's own search page. */
    suspend fun search(context: Context, query: String): List<Video> {
        val html = Net.get(context, "https://www.youtube.com/results?search_query=${Uri.encode(query)}", 60 * MIN, agent = Net.DESKTOP).text
        // The data sits in one of two layouts, and YouTube switches between them.
        val from = html.indexOf("{\"responseContext\"", listOf("var ytInitialData = ", "id=\"yt-initial-data\"").maxOf { html.indexOf(it) }.coerceAtLeast(0))
        if (from < 0) throw IOException("No results found on the page")
        val out = ArrayList<Video>()
        fun walk(o: Any?) {
            when (o) {
                is JSONObject -> {
                    o.optJSONObject("videoRenderer")?.let { v ->
                        fun text(k: String) = v.optJSONObject(k)?.let { t -> t.optString("simpleText").ifEmpty { t.optJSONArray("runs")?.let { r -> (0 until r.length()).joinToString("") { r.getJSONObject(it).optString("text") } } } }.orEmpty()
                        val info = listOf(text("ownerText"), text("lengthText"), text("publishedTimeText")).filter { it.isNotEmpty() }
                        out += Video(v.optString("videoId"), text("title"), info.joinToString("  ·  "), 0, false)
                    }
                    o.keys().forEach { walk(o.opt(it)) }
                }
                is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
            }
        }
        walk(JSONTokener(html.substring(from)).nextValue())
        return out.filter { it.id.matches(Regex("[\\w-]{11}")) && it.title.isNotBlank() }.distinctBy { it.id }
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
