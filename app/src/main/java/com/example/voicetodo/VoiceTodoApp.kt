package com.example.voicetodo

import android.app.Application
import com.example.voicetodo.data.AppDatabase
import com.example.voicetodo.data.Prefs
import com.example.voicetodo.notify.LiveHub
import com.example.voicetodo.notify.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

class VoiceTodoApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
        val db = AppDatabase.get(this)
        val hub = db.hubDao()
        val prefs = Prefs.get(this)
        // Any change to the plan re-arms the next alarm and redraws the live notification.
        scope.launch {
            merge(
                db.todoDao().observeAll(), hub.blocks(), hub.blockLogs(0), hub.goals(), hub.milestones(),
                hub.habits(), hub.habitLogs(), prefs.alarmsOn, prefs.schoolOn, prefs.liveOn, prefs.marketOn, prefs.marketTimes
            ).debounce(300).collect { runCatching { LiveHub.refresh(this@VoiceTodoApp) } }
        }
    }
}
