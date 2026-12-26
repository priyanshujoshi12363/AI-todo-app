package com.example.voicetodo.net

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Text plus when it was fetched, so screens can say how old it is. */
data class Fetched(val text: String, val at: Long, val stale: Boolean)

/** Tiny GET client with a disk cache: fresh copies skip the network, old copies cover for being offline. */
object Net {
    private const val AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

    /** YouTube's search page only has readable results in its computer version. */
    const val DESKTOP = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"

    /** [key] names the cached copy when the address itself changes every time (e.g. contains the current time). */
    suspend fun get(context: Context, url: String, maxAgeMs: Long, force: Boolean = false, key: String = url, agent: String = AGENT): Fetched = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "feeds").apply { mkdirs() }
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        val file = File(dir, name)
        val age = System.currentTimeMillis() - file.lastModified()
        if (!force && file.exists() && age in 0..maxAgeMs) return@withContext Fetched(file.readText(), file.lastModified(), false)
        try {
            val text = download(url, agent)
            val tmp = File.createTempFile(name, null, dir)
            tmp.writeText(text)
            tmp.renameTo(file)
            Fetched(text, System.currentTimeMillis(), false)
        } catch (e: IOException) {
            if (file.exists()) Fetched(file.readText(), file.lastModified(), true) else throw e
        }
    }

    /** Straight from the network, for live prices. */
    suspend fun live(url: String): String = withContext(Dispatchers.IO) { download(url) }

    private fun download(url: String, agent: String = AGENT): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 15_000
            setRequestProperty("User-Agent", agent)
            setRequestProperty("Accept-Language", "en-IN,en;q=0.9")
            setRequestProperty("Cookie", "SOCS=CAI") // skips the YouTube consent page when looking up a channel
        }
        try {
            if (conn.responseCode !in 200..299) throw IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }
}
