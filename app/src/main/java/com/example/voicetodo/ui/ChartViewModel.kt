package com.example.voicetodo.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicetodo.net.Candle
import com.example.voicetodo.net.Frame
import com.example.voicetodo.net.Markets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One open chart: first page, older pages as the user scrolls back, and live updates. */
class ChartViewModel(app: Application) : AndroidViewModel(app) {
    var candles by mutableStateOf<List<Candle>>(emptyList()); private set
    var stats by mutableStateOf<Markets.Stats?>(null); private set
    var loading by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    /** True while the newest candle is being refreshed successfully. */
    var live by mutableStateOf(false); private set
    var frame by mutableStateOf(Frame.M15); private set
    private var symbol = ""
    private var job: Job? = null
    private var olderJob: Job? = null
    private var exhausted = false

    /** Runs until cancelled by the screen leaving, so nothing polls in the background. */
    fun open(newSymbol: String, newFrame: Frame) {
        close()
        if (newSymbol != symbol) stats = null
        symbol = newSymbol; frame = newFrame; candles = emptyList(); failed = false; loading = true; exhausted = false
        job = viewModelScope.launch {
            try {
                candles = withContext(Dispatchers.Default) { Markets.candles(getApplication(), newSymbol, newFrame) }.first
            } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true; return@launch } finally { loading = false }
            if (Markets.isDelta(newSymbol)) follow(newSymbol, newFrame)
        }
    }

    private suspend fun follow(s: String, f: Frame) {
        var tick = 0
        while (true) {
            try {
                if (tick++ % 5 == 0) stats = withContext(Dispatchers.Default) { Markets.stats(s) }
                val fresh = withContext(Dispatchers.Default) { Markets.latest(s, f) }
                if (fresh.isNotEmpty()) candles = candles.filter { it.time < fresh.first().time } + fresh
                live = true
            } catch (e: CancellationException) { throw e } catch (e: Exception) { live = false }
            delay(if (live) 2_000 else 8_000)
        }
    }

    fun loadOlder() {
        if (olderJob?.isActive == true || exhausted || candles.isEmpty()) return
        val s = symbol; val f = frame; val before = candles.first().time
        olderJob = viewModelScope.launch {
            try {
                val page = withContext(Dispatchers.Default) { Markets.older(s, f, before) }
                if (page.isEmpty()) exhausted = true else candles = page + candles
            } catch (e: CancellationException) { throw e } catch (e: Exception) { delay(3_000) }
        }
    }

    fun close() { job?.cancel(); olderJob?.cancel(); live = false }
}
