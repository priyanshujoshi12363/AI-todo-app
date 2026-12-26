package com.example.voicetodo.net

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
