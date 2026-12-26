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
    /** Daily market analysis reminders, minutes from midnight. */
    val marketOn = MutableStateFlow(sp.getBoolean("market", true))
    val marketTimes = MutableStateFlow(sp.getString("marketTimes", null)?.split(",")?.mapNotNull(String::toIntOrNull)?.takeIf { it.size == 2 } ?: listOf(5 * 60, 18 * 60))
    /** When the current break ends (epoch millis), 0 when not on a break. */
    val breakUntil = MutableStateFlow(sp.getLong("break", 0L))

    /** (symbol, name) pairs on the markets list. */
    val watchlist = MutableStateFlow(pairs("watchlist", DEFAULT_WATCHLIST))
    /** (label, search query) pairs for the news tabs. */
    val newsTopics = MutableStateFlow(pairs("news", DEFAULT_TOPICS))

    private fun pairs(key: String, default: List<Pair<String, String>>): List<Pair<String, String>> =
        sp.getString(key, null)?.lines()?.mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { it[0] to it[1] } } ?: default
    private fun savePairs(key: String, v: List<Pair<String, String>>) =
        sp.edit().putString(key, v.joinToString("\n") { "${it.first}\t${it.second}" }).apply()

    fun setWatchlist(v: List<Pair<String, String>>) { savePairs("watchlist", v); watchlist.value = v }
    fun setNewsTopics(v: List<Pair<String, String>>) { savePairs("news", v); newsTopics.value = v }

    fun setAlarms(v: Boolean) { sp.edit().putBoolean("alarms", v).apply(); alarmsOn.value = v }
    fun setSchool(v: Boolean) { sp.edit().putBoolean("school", v).apply(); schoolOn.value = v }
    fun setLive(v: Boolean) { sp.edit().putBoolean("live", v).apply(); liveOn.value = v }
    fun setMarket(v: Boolean) { sp.edit().putBoolean("market", v).apply(); marketOn.value = v }
    fun setMarketTimes(v: List<Int>) { sp.edit().putString("marketTimes", v.joinToString(",")).apply(); marketTimes.value = v }
    fun setBuzz(v: Int) { sp.edit().putInt("buzz", v).apply(); buzzSeconds.value = v }
    fun setBreak(until: Long) { sp.edit().putLong("break", until).apply(); breakUntil.value = until }

    companion object {
        /** "D:" means Delta Exchange; the rest are Yahoo Finance symbols. */
        val DEFAULT_WATCHLIST = listOf(
            "D:XAUTUSD" to "Gold", "D:BTCUSD" to "Bitcoin", "D:ETHUSD" to "Ethereum", "D:SOLUSD" to "Solana", "D:BNBUSD" to "BNB",
            "D:XRPUSD" to "XRP", "D:DOGEUSD" to "Dogecoin", "D:SILVERUSD" to "Silver", "^NSEI" to "Nifty 50", "^BSESN" to "Sensex",
            "^IXIC" to "Nasdaq", "NVDA" to "Nvidia", "INR=X" to "US dollar in rupees"
        )
        val DEFAULT_TOPICS = listOf(
            "Gold" to "gold price", "Bitcoin" to "bitcoin crypto", "Stocks" to "indian stock market", "AI" to "artificial intelligence",
            "Startups" to "startup funding", "Chess" to "chess"
        )

        @Volatile private var INSTANCE: Prefs? = null
        fun get(context: Context): Prefs = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Prefs(context.applicationContext).also { INSTANCE = it }
        }
    }
}
