package com.example.voicetodo.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicetodo.data.TodoRepository
import com.example.voicetodo.nlp.AiModel
import com.example.voicetodo.nlp.Assistant
import com.example.voicetodo.nlp.LocalAi
import com.example.voicetodo.nlp.TodoParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatMsg(val user: Boolean, val text: String, val needsModel: Boolean = false)

enum class AiState { NONE, LOADING, READY, FAILED }

class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val ai = LocalAi.get(app)
    private val assistant = Assistant(app)
    private val todos = TodoRepository(app)

    var state by mutableStateOf(AiState.NONE); private set
    var model by mutableStateOf<AiModel?>(null); private set
    var download by mutableStateOf<LocalAi.Download>(LocalAi.Download.None); private set
    var importing by mutableStateOf<Int?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var messages by mutableStateOf(listOf<ChatMsg>()); private set
    var thinking by mutableStateOf(false); private set
    private var poll: Job? = null

    /** Called when the Ask screen opens: the model takes a lot of memory, so never load it at app start. */
    fun open() {
        if (state == AiState.LOADING || state == AiState.READY) return
        watchDownload()
        if (ai.installed() != null) load()
    }

    private fun load() {
        state = AiState.LOADING
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { ai.load() }
            model = ai.loaded
            state = if (ok) AiState.READY else AiState.FAILED
        }
    }

    fun getModel(m: AiModel) {
        error = ai.startDownload(m)
        if (error == null) watchDownload()
    }

    private fun watchDownload() {
        poll?.cancel()
        poll = viewModelScope.launch {
            while (true) {
                val d = withContext(Dispatchers.IO) { ai.download() }
                download = d
                when (d) {
                    is LocalAi.Download.Running -> delay(1000)
                    is LocalAi.Download.Failed -> { error = d.reason; return@launch }
                    LocalAi.Download.Done -> { withContext(Dispatchers.Default) { ai.close() }; load(); return@launch }
                    LocalAi.Download.None -> return@launch
                }
            }
        }
    }

    fun cancelDownload() { poll?.cancel(); ai.cancelDownload(); download = LocalAi.Download.None }

    fun importModel(uri: Uri) {
        if (importing != null) return
        importing = 0; error = null
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { ai.import(uri) { importing = it } }
            importing = null
            if (ok) load() else error = "Couldn't read that file. It should be a .task model."
        }
    }

    fun removeModel() = viewModelScope.launch {
        withContext(Dispatchers.IO) { ai.remove() }
        model = null; state = AiState.NONE
    }

    fun send(text: String) {
        val q = text.trim()
        if (q.isEmpty() || thinking) return
        messages = messages + ChatMsg(true, q)
        thinking = true
        viewModelScope.launch {
            try { reply(q) } finally { thinking = false }
        }
    }

    private suspend fun reply(q: String) {
        Assistant.taskRequest(q)?.let { request ->
            val saved = withContext(Dispatchers.Default) { TodoParser.parseMultiple(request).map { todos.add(it) } }
            messages = messages + ChatMsg(false, "Added:\n" + saved.joinToString("\n") { t -> "• ${t.title}" + (t.dueAt?.let { ", ${formatDue(it)}" } ?: "") })
            return
        }
        withContext(Dispatchers.Default) { assistant.direct(q) }?.let { messages = messages + ChatMsg(false, it); return }
        if (state != AiState.READY) {
            messages = messages + ChatMsg(false, if (state == AiState.LOADING) "The AI is still loading. Try again in a moment." else "I can answer that once the offline AI is on this phone.", needsModel = state != AiState.LOADING)
            return
        }
        // Recent turns only, trimmed, so the prompt fits the smallest model.
        val history = messages.filter { !it.needsModel && it.text.isNotBlank() }.takeLast(5).map { it.user to it.text.take(500) }.dropWhile { !it.first }
        messages = messages + ChatMsg(false, "")
        val raw = StringBuilder()
        val ok = withContext(Dispatchers.Default) {
            ai.answer(assistant.systemPrompt(), history) { part ->
                raw.append(part)
                val shown = LocalAi.clean(raw.toString())
                viewModelScope.launch { messages = messages.dropLast(1) + ChatMsg(false, shown) }
            }
        }
        if (raw.isBlank()) messages = messages.dropLast(1) + ChatMsg(false, if (ok) "No answer. Try asking another way." else "The AI ran into a problem. Try a shorter question.")
    }

    fun stop() = ai.stop()
    fun clear() { if (!thinking) messages = emptyList() }
}
