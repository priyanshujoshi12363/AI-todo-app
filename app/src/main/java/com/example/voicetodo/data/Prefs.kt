package com.example.voicetodo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** Small app-wide switches. */
class Prefs private constructor(context: Context) {
    private val sp = context.getSharedPreferences("hub", Context.MODE_PRIVATE)

    val alarmsOn = MutableStateFlow(sp.getBoolean("alarms", true))
    /** Off during holidays: keeps the school timetable but stops showing and buzzing it. */
    val schoolOn = MutableStateFlow(sp.getBoolean("school", true))
    val liveOn = MutableStateFlow(sp.getBoolean("live", true))
    val buzzSeconds = MutableStateFlow(sp.getInt("buzz", 10))
    /** When the current break ends (epoch millis), 0 when not on a break. */
    val breakUntil = MutableStateFlow(sp.getLong("break", 0L))

    fun setAlarms(v: Boolean) { sp.edit().putBoolean("alarms", v).apply(); alarmsOn.value = v }
    fun setSchool(v: Boolean) { sp.edit().putBoolean("school", v).apply(); schoolOn.value = v }
    fun setLive(v: Boolean) { sp.edit().putBoolean("live", v).apply(); liveOn.value = v }
    fun setBuzz(v: Int) { sp.edit().putInt("buzz", v).apply(); buzzSeconds.value = v }
    fun setBreak(until: Long) { sp.edit().putLong("break", until).apply(); breakUntil.value = until }

    companion object {
        @Volatile private var INSTANCE: Prefs? = null
        fun get(context: Context): Prefs = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Prefs(context.applicationContext).also { INSTANCE = it }
        }
    }
}
