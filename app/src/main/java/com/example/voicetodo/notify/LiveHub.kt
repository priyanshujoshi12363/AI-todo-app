package com.example.voicetodo.notify

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.getSystemService
import com.example.voicetodo.MainActivity
import com.example.voicetodo.R
import com.example.voicetodo.data.AppDatabase
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.BlockLog
import com.example.voicetodo.data.Prefs
import com.example.voicetodo.data.Table
import com.example.voicetodo.schedule.DayStats
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.Slot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Keeps the outside world in step with the plan: one alarm armed for the next change in the
 * timetable, and one ongoing notification showing now / next / today's progress / milestones.
 */
object LiveHub {
    private const val LIVE_ID = NotificationHelper.QUICK_NOTIF_ID
    private const val BLOCK_ID = 900001
    private const val BREAK_ID = 900002
    private val hm = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val lock = Mutex()
    private var lastAdded: Pair<String, Long>? = null

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Blocks that count right now (school timetable can be paused for holidays). */
    fun active(blocks: List<Block>, schoolOn: Boolean) =
        if (schoolOn) blocks else blocks.filter { it.kind != Table.SCHOOL }

    suspend fun refresh(context: Context, justAdded: String? = null) = lock.withLock {
        val app = context.applicationContext
        val prefs = Prefs.get(app)
        val blocks = active(AppDatabase.get(app).hubDao().blocksNow(), prefs.schoolOn.value)
        val now = LocalDateTime.now()
        armNext(app, blocks, now, prefs.alarmsOn.value)
        if (justAdded != null) lastAdded = justAdded to System.currentTimeMillis()
        val added = lastAdded?.takeIf { System.currentTimeMillis() - it.second < 5_000 }?.first
        if (prefs.liveOn.value) showLive(app, blocks, now, added)
        else app.getSystemService<NotificationManager>()?.cancel(LIVE_ID)
    }

    // --- timetable alarm ---

    private fun armNext(context: Context, blocks: List<Block>, now: LocalDateTime, alarmsOn: Boolean) {
        val at = Schedule.nextBoundary(blocks, now)
        val rings = alarmsOn && Schedule.startingAt(blocks, at).any { it.block.vibrate }
        val intent = Intent(context, BlockReceiver::class.java).setAction(BlockReceiver.TICK)
            .putExtra(BlockReceiver.EXTRA_AT, millis(at))
        arm(context, 31, intent, millis(at), loud = rings)
    }

    /** [loud] uses the alarm-clock API, which Android never delays; quiet refreshes use a normal exact alarm. */
    private fun arm(context: Context, code: Int, intent: Intent, at: Long, loud: Boolean) {
        val am = context.getSystemService<AlarmManager>() ?: return
        val pi = PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        when {
            exact && loud -> am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openApp(context, 32)), pi)
            exact -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    fun startBreak(context: Context, minutes: Int) {
        val until = System.currentTimeMillis() + minutes * 60_000L
        Prefs.get(context).setBreak(until)
        arm(context, 33, Intent(context, BlockReceiver::class.java).setAction(BlockReceiver.BREAK_OVER), until, loud = true)
    }

    fun endBreak(context: Context) {
        Prefs.get(context).setBreak(0)
        val pi = PendingIntent.getBroadcast(
            context, 33, Intent(context, BlockReceiver::class.java).setAction(BlockReceiver.BREAK_OVER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService<AlarmManager>()?.cancel(pi)
    }

    // --- notifications ---

    private fun openApp(context: Context, code: Int, voice: Boolean = false): PendingIntent =
        PendingIntent.getActivity(
            context, code,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_VOICE, voice),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun broadcast(context: Context, action: String, code: Int, blockId: Long = -1, day: Long = 0) =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, BlockReceiver::class.java).setAction(action)
                .putExtra(BlockReceiver.EXTRA_BLOCK, blockId).putExtra(BlockReceiver.EXTRA_DAY, day),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private suspend fun showLive(context: Context, blocks: List<Block>, now: LocalDateTime, justAdded: String?) {
        val stats = DayStats.load(context, blocks, now.toLocalDate())
        val current = Schedule.nowAt(blocks, now)
        val next = Schedule.nextAfter(blocks, now)

        val nextText = next?.let {
            val day = if (it.date == now.toLocalDate()) "" else it.start.format(DateTimeFormatter.ofPattern("EEE ", Locale.ENGLISH))
            "Next: ${it.block.title} at $day${it.start.format(hm)}"
        }
        val title = when {
            current != null -> "${current.block.title} until ${current.end.format(hm)}"
            nextText != null -> nextText
            else -> "Plan your day"
        }
        val summary = "Today ${stats.percent}% · ${stats.done} of ${stats.planned} done"

        val lines = buildList {
            justAdded?.let { add("Added: $it") }
            if (current != null && nextText != null) add(nextText)
            add(summary)
            if (stats.openTasks.isNotEmpty()) {
                add("")
                stats.openTasks.take(4).forEach { t ->
                    val time = t.dueAt?.let {
                        Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(hm) + "  "
                    }.orEmpty()
                    add("○ $time${t.title}")
                }
                if (stats.openTasks.size > 4) add("+${stats.openTasks.size - 4} more tasks")
            }
            if (stats.habitsLeft.isNotEmpty()) add("Habits left: " + stats.habitsLeft.joinToString(", "))
            if (stats.goals.isNotEmpty()) {
                add("")
                stats.goals.take(4).forEach { g ->
                    add("${g.title}  ${g.done}/${g.total}" + (g.next?.let { "  → $it" } ?: ""))
                }
            }
        }

        val reply = RemoteInput.Builder(NotificationHelper.KEY_QUICK_TEXT).setLabel("Finish deck and call papa at 6 pm").build()
        val replyPending = PendingIntent.getBroadcast(
            context, 7, Intent(context, QuickAddReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        )

        val b = NotificationCompat.Builder(context, NotificationHelper.QUICK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat)
            .setColor(0xFFB56A00.toInt())
            .setContentTitle(title)
            .setContentText(justAdded?.let { "Added: $it" } ?: summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setContentIntent(openApp(context, 8))
            .addAction(NotificationCompat.Action.Builder(R.drawable.ic_check, "Add task", replyPending)
                .addRemoteInput(reply).setAllowGeneratedReplies(false).build())
            .addAction(R.drawable.ic_stat, "Speak", openApp(context, 9, voice = true))
        if (stats.planned > 0) b.setProgress(100, stats.percent, false)
        if (current != null) {
            // The system ticks this every second without the app running.
            b.setWhen(millis(current.end)).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            if (current.block.kind == Table.MY_DAY && current.block.id !in stats.doneBlocks) {
                b.addAction(R.drawable.ic_check, "Block done",
                    broadcast(context, BlockReceiver.DONE, 34, current.block.id, current.date.toEpochDay()))
            }
        } else b.setShowWhen(false)

        context.getSystemService<NotificationManager>()?.notify(LIVE_ID, b.build())
    }

    fun announce(context: Context, slots: List<Slot>) {
        val main = slots.maxBy { if (it.block.kind == Table.SCHOOL) 1 else 0 }
        val text = listOf("Until ${main.end.format(hm)}", main.block.note).filter { it.isNotBlank() }.joinToString("\n")
        val n = NotificationCompat.Builder(context, NotificationHelper.BLOCK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFFB56A00.toInt())
            .setContentTitle("Start: ${slots.map { it.block.title }.distinct().joinToString(" + ")}")
            .setContentText(text.replace("\n", " · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setTimeoutAfter(main.block.lengthMin * 60_000L)
            .setContentIntent(broadcastOpen(context))
            .setDeleteIntent(broadcast(context, BlockReceiver.STOP, 35))
            .addAction(R.drawable.ic_check, "Stop buzzing", broadcast(context, BlockReceiver.STOP, 35))
            .build()
        context.getSystemService<NotificationManager>()?.notify(BLOCK_ID, n)
    }

    private fun broadcastOpen(context: Context) = openApp(context, 36)

    fun announceBreakOver(context: Context) {
        val n = NotificationCompat.Builder(context, NotificationHelper.BLOCK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFFB56A00.toInt())
            .setContentTitle("Break's over").setContentText("Back to the plan.")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true).setContentIntent(openApp(context, 36))
            .setDeleteIntent(broadcast(context, BlockReceiver.STOP, 35))
            .addAction(R.drawable.ic_check, "Stop buzzing", broadcast(context, BlockReceiver.STOP, 35))
            .build()
        context.getSystemService<NotificationManager>()?.notify(BREAK_ID, n)
    }

    fun dismissAlerts(context: Context) {
        context.getSystemService<NotificationManager>()?.run { cancel(BLOCK_ID); cancel(BREAK_ID) }
    }
}

/** Runs at every timetable change, and handles the buttons on the notifications. */
class BlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                when (intent.action) {
                    TICK -> tick(app, intent.getLongExtra(EXTRA_AT, 0))
                    STOP -> { Buzzer.stop(app); LiveHub.dismissAlerts(app) }
                    DONE -> {
                        val id = intent.getLongExtra(EXTRA_BLOCK, -1)
                        if (id > 0) AppDatabase.get(app).hubDao().log(BlockLog(id, intent.getLongExtra(EXTRA_DAY, 0)))
                        LiveHub.refresh(app)
                    }
                    BREAK_OVER -> {
                        Prefs.get(app).setBreak(0)
                        LiveHub.announceBreakOver(app)
                        val s = Prefs.get(app).buzzSeconds.value
                        Buzzer.buzz(app, s)
                        delay(s * 1000L + 300)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun tick(app: Context, atMillis: Long) {
        val prefs = Prefs.get(app)
        val at = Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val late = System.currentTimeMillis() - atMillis
        val blocks = LiveHub.active(AppDatabase.get(app).hubDao().blocksNow(), prefs.schoolOn.value)
        val ringing = Schedule.startingAt(blocks, at).filter { it.block.vibrate }
        LiveHub.refresh(app)
        if (prefs.alarmsOn.value && ringing.isNotEmpty() && late in -5_000..10 * 60_000L) {
            LiveHub.announce(app, ringing)
            val s = prefs.buzzSeconds.value
            Buzzer.buzz(app, s)
            delay(s * 1000L + 300) // keep the process alive until the vibration finishes
        }
    }

    companion object {
        const val TICK = "com.example.voicetodo.TICK"
        const val STOP = "com.example.voicetodo.STOP"
        const val DONE = "com.example.voicetodo.DONE"
        const val BREAK_OVER = "com.example.voicetodo.BREAK_OVER"
        const val EXTRA_AT = "at"
        const val EXTRA_BLOCK = "block"
        const val EXTRA_DAY = "day"
    }
}
