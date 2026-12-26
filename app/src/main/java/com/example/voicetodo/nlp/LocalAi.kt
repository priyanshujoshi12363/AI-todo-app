package com.example.voicetodo.nlp

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.PromptTemplates
import java.io.File

/** Models that download without an account, plus Gemma for anyone who has the file already. */
enum class AiModel(val file: String, val label: String, val size: Long, val tokens: Int, val url: String?) {
    SMART(
        "smart.task", "Smart", 1_598_556_720L, 3072,
        "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.task"
    ),
    GEMMA("gemma.task", "Gemma", 0, 2048, null),
    FAST(
        "fast.task", "Fast", 546_660_344L, 1280,
        "https://huggingface.co/litert-community/Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
    )
}

/** The on-device language model. Nothing typed here leaves the phone. */
class LocalAi private constructor(private val context: Context) {
    private var engine: LlmInference? = null
    private var session: LlmInferenceSession? = null
    var loaded: AiModel? = null; private set
    private val sp = context.getSharedPreferences("hub", Context.MODE_PRIVATE)
    private val dm = context.getSystemService(DownloadManager::class.java)

    private fun dir() = File(context.getExternalFilesDir(null), "llm").apply { mkdirs() }
    fun file(m: AiModel) = File(dir(), m.file)
    /** The best model on this phone. */
    fun installed(): AiModel? = AiModel.entries.firstOrNull { file(it).exists() }

    /** Slow and memory-hungry: call off the main thread, and only when the AI is about to be used. */
    @Synchronized
    fun load(): Boolean {
        if (engine != null) return true
        val m = installed() ?: return false
        return try {
            engine = LlmInference.createFromOptions(
                context, LlmInference.LlmInferenceOptions.builder().setModelPath(file(m).absolutePath).setMaxTokens(m.tokens).setMaxTopK(40).build()
            )
            loaded = m; true
        } catch (t: Throwable) { Log.e(TAG, "Couldn't load ${m.file}", t); false }
    }

    /** Streams an answer. [history] is (fromUser, text), oldest first. Blocks until the answer is complete. */
    fun answer(system: String, history: List<Pair<Boolean, String>>, onText: (String) -> Unit): Boolean {
        val e = engine ?: return false
        val m = loaded!!
        return try {
            newSession(e).let { s ->
                session = s
                s.addQueryChunk(prompt(m, system, history))
                s.generateResponseAsync { part, _ -> if (!part.isNullOrEmpty()) onText(part) }.get()
            }
            true
        } catch (t: Throwable) { Log.e(TAG, "Answer failed", t); false }
        finally { session?.let { runCatching { it.close() } }; session = null }
    }

    fun stop() { runCatching { session?.cancelGenerateResponseAsync() } }

    fun improveNote(rough: String): String? {
        val out = StringBuilder()
        val ok = load() && answer(
            "You fix notes. Correct grammar, spelling and punctuation. Keep every fact and the meaning. Use short paragraphs, and \"- \" bullets for lists. Reply with the improved note only.",
            listOf(true to rough)
        ) { out.append(it) }
        return out.toString().let(::clean).takeIf { ok && it.isNotBlank() }
    }

    private fun newSession(e: LlmInference) = LlmInferenceSession.createFromOptions(
        e, LlmInferenceSession.LlmInferenceSessionOptions.builder().setTopK(40).setTopP(0.9f).setTemperature(0.6f)
            // The whole conversation is formatted below, so the model file's own wrapper is switched off.
            .setPromptTemplates(
                PromptTemplates.builder().setUserPrefix("").setUserSuffix("").setModelPrefix("").setModelSuffix("").setSystemPrefix("").setSystemSuffix("").build()
            ).build()
    )

    private fun prompt(m: AiModel, system: String, history: List<Pair<Boolean, String>>): String = buildString {
        if (m == AiModel.GEMMA) {
            history.forEachIndexed { i, (user, text) ->
                append("<start_of_turn>").append(if (user) "user" else "model").append('\n')
                if (i == 0) append(system).append("\n\n")
                append(text).append("<end_of_turn>\n")
            }
            append("<start_of_turn>model\n")
        } else {
            append("<|im_start|>system\n").append(system).append("<|im_end|>\n")
            history.forEach { (user, text) -> append("<|im_start|>").append(if (user) "user" else "assistant").append('\n').append(text).append("<|im_end|>\n") }
            append("<|im_start|>assistant\n")
        }
    }

    // --- download, handled by Android so it survives leaving the app and resumes on a bad connection ---

    sealed interface Download {
        data object None : Download
        data class Running(val model: AiModel, val percent: Int, val waiting: Boolean) : Download
        data class Failed(val reason: String) : Download
        data object Done : Download
    }

    fun startDownload(m: AiModel): String? {
        val free = dir().usableSpace
        if (free < m.size + 300_000_000L) return "Not enough space. This needs ${m.size / 1_000_000 + 300} MB free."
        cancelDownload()
        val id = dm.enqueue(
            DownloadManager.Request(Uri.parse(m.url)).setTitle("Summit AI (${m.label})")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(context, null, "llm/${m.file}.part")
        )
        sp.edit().putLong("dl", id).putString("dlModel", m.name).apply()
        return null
    }

    fun cancelDownload() {
        val id = sp.getLong("dl", -1)
        if (id >= 0) dm.remove(id)
        sp.edit().remove("dl").remove("dlModel").apply()
    }

    fun download(): Download {
        val id = sp.getLong("dl", -1)
        val m = AiModel.entries.find { it.name == sp.getString("dlModel", null) }
        if (id < 0 || m == null) return Download.None
        dm.query(DownloadManager.Query().setFilterById(id)).use { c ->
            if (!c.moveToFirst()) { sp.edit().remove("dl").apply(); return Download.None }
            fun long(col: String) = c.getLong(c.getColumnIndexOrThrow(col))
            return when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val part = File(dir(), "${m.file}.part")
                    val ok = part.length() == m.size && part.renameTo(file(m))
                    if (ok) keepOnly(m)
                    if (ok) sp.edit().remove("dl").remove("dlModel").apply() else cancelDownload()
                    if (ok) Download.Done else Download.Failed("The download was incomplete. Try again.")
                }
                DownloadManager.STATUS_FAILED -> { cancelDownload(); Download.Failed("The download failed. Check your connection and free space.") }
                else -> Download.Running(
                    m, (long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR) * 100 / m.size).toInt().coerceIn(0, 100),
                    long(DownloadManager.COLUMN_STATUS).toInt() != DownloadManager.STATUS_RUNNING
                )
            }
        }
    }

    /** Copies a model file the user already has. */
    fun import(uri: Uri, onProgress: (Int) -> Unit): Boolean {
        val part = File(dir(), "import.part")
        return try {
            val total = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1
            context.contentResolver.openInputStream(uri)!!.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(1 shl 20); var done = 0L
                    while (true) {
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (total > 0) onProgress((done * 100 / total).toInt())
                    }
                }
            }
            val target = AiModel.entries.find { it.size == part.length() } ?: AiModel.GEMMA
            close()
            part.renameTo(file(target)).also { if (it) keepOnly(target) }
        } catch (t: Throwable) { Log.e(TAG, "Import failed", t); false } finally { part.delete() }
    }

    /** One model at a time: they're big, and the newest choice should be the one in use. */
    private fun keepOnly(m: AiModel) = AiModel.entries.filter { it != m }.forEach { file(it).delete() }

    fun remove() { close(); AiModel.entries.forEach { file(it).delete() } }

    @Synchronized
    fun close() { runCatching { engine?.close() }; engine = null; loaded = null }

    companion object {
        private const val TAG = "LocalAi"
        fun clean(s: String) = s.replace(Regex("<\\|im_end\\|>|<\\|im_start\\|>|<\\|endoftext\\|>|<end_of_turn>|<start_of_turn>"), "").trimStart()

        @Volatile private var INSTANCE: LocalAi? = null
        /** One shared engine: loading a model twice would run the phone out of memory. */
        fun get(context: Context): LocalAi = INSTANCE ?: synchronized(this) { INSTANCE ?: LocalAi(context.applicationContext).also { INSTANCE = it } }
    }
}
