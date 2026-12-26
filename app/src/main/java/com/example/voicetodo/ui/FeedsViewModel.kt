package com.example.voicetodo.ui

import android.util.Log
import kotlinx.coroutines.Job
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicetodo.data.AppDatabase
import com.example.voicetodo.data.Channel
import com.example.voicetodo.data.Prefs
import com.example.voicetodo.data.Starter
import com.example.voicetodo.net.Markets
import com.example.voicetodo.net.News
import com.example.voicetodo.net.YouTube
import com.example.voicetodo.notify.LiveHub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Loading, content (possibly old) and error for one feed. */
data class Load<T>(val data: T? = null, val busy: Boolean = false, val failed: Boolean = false)

class FeedsViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).hubDao()
    val prefs = Prefs.get(app)

    private suspend fun <T> attempt(get: () -> Load<T>, set: (Load<T>) -> Unit, block: suspend () -> T) {
        set(get().copy(busy = true, failed = false))
        try { set(Load(withContext(Dispatchers.Default) { block() })) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.w("Feeds", "Couldn't load", e); set(get().copy(busy = false, failed = true)) }
    }

    // --- markets ---
    var board by mutableStateOf(Load<Markets.Board>()); private set
    fun loadBoard(force: Boolean = false) = viewModelScope.launch {
        // The dollar rate is always fetched: gold per 10 g in rupees needs it.
        val symbols = (prefs.watchlist.value.map { it.first } + listOf("INR=X")).distinct()
        attempt({ board }, { board = it }) { Markets.board(getApplication(), symbols, force) }
    }

    suspend fun searchSymbols(q: String): List<Markets.Hit>? = runCatching { withContext(Dispatchers.Default) { Markets.search(getApplication(), q) } }.getOrNull()
    fun addSymbol(h: Markets.Hit) {
        if (prefs.watchlist.value.none { it.first == h.symbol }) prefs.setWatchlist(prefs.watchlist.value + (h.symbol to h.name.replace('\t', ' ')))
        loadBoard(force = true)
    }
    fun removeSymbol(symbol: String) = prefs.setWatchlist(prefs.watchlist.value.filter { it.first != symbol })

    // --- news ---
    val news = mutableStateMapOf<String, Load<News.Page>>()
    fun loadNews(query: String, force: Boolean = false) = viewModelScope.launch {
        attempt({ news[query] ?: Load() }, { news[query] = it }) { News.load(getApplication(), query, force) }
    }

    // --- videos ---
    var watchTopic by mutableStateOf("")
    val channels = dao.channels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null as List<Channel>?)
    val videos = mutableStateMapOf<String, Load<List<YouTube.Video>>>()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val sp = app.getSharedPreferences("hub", 0)
            if (!sp.getBoolean("channels", false)) {
                dao.insertChannels(Starter.CHANNELS)
                sp.edit().putBoolean("channels", true).apply()
            }
        }
    }

    /** Newest uploads of a topic's channels, interleaved so one busy channel can't take over. */
    fun loadVideos(topic: String, list: List<Channel>, force: Boolean = false) = viewModelScope.launch {
        attempt({ videos[topic] ?: Load() }, { videos[topic] = it }) {
            coroutineScope {
                val lists = list.map { c -> async(Dispatchers.IO) { runCatching { YouTube.uploads(getApplication(), c.channelId, c.name, force) } } }.awaitAll()
                if (lists.isNotEmpty() && lists.all { it.isFailure }) throw java.io.IOException("offline")
                val ok = lists.map { it.getOrDefault(emptyList()) }
                (0 until (ok.maxOfOrNull { it.size } ?: 0)).flatMap { i -> ok.mapNotNull { it.getOrNull(i) }.sortedByDescending { it.at } }
            }
        }
    }

    /** What's typed, and the search being shown (blank when browsing channels). */
    var searchText by mutableStateOf("")
    var searched by mutableStateOf(""); private set
    var found by mutableStateOf(Load<List<YouTube.Video>>()); private set
    private var searchJob: Job? = null
    fun search(query: String) {
        val q = query.trim()
        searchJob?.cancel()
        searchText = q; searched = q; found = Load()
        if (q.isNotEmpty()) searchJob = viewModelScope.launch { attempt({ found }, { found = it }) { YouTube.search(getApplication(), q) } }
    }

    suspend fun addChannel(input: String, topic: String): String? = try {
        val (id, name) = withContext(Dispatchers.Default) { YouTube.findChannel(getApplication(), input) }
        dao.save(Channel(id, name, topic, 99)); null
    } catch (e: CancellationException) { throw e } catch (e: Exception) { "Couldn't find that channel. Paste its YouTube link." }

    fun removeChannel(c: Channel) = viewModelScope.launch { dao.deleteChannel(c.channelId) }

    fun startBreak(min: Int) = LiveHub.startBreak(getApplication(), min)
    fun endBreak() = LiveHub.endBreak(getApplication())
}
