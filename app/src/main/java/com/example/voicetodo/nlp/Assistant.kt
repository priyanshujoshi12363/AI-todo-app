package com.example.voicetodo.nlp

import android.content.Context
import com.example.voicetodo.data.AppDatabase
import com.example.voicetodo.data.Prefs
import com.example.voicetodo.data.Todo
import com.example.voicetodo.notify.LiveHub
import com.example.voicetodo.schedule.DayStats
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.Slot
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Knows the user's plan. Questions about the timetable, tasks, habits and goals are answered straight
 * from the database: instant, exact, and working before any model is downloaded. The rest goes to the model.
 */
class Assistant(private val context: Context) {
    private val hm = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    private data class Snapshot(val now: LocalDateTime, val slots: List<Slot>, val current: Slot?, val next: Slot?, val stats: DayStats, val tomorrow: List<Slot>, val todos: List<Todo>)

    private suspend fun snapshot(): Snapshot {
        val db = AppDatabase.get(context)
        val blocks = LiveHub.active(db.hubDao().blocksNow(), Prefs.get(context).schoolOn.value)
        val now = LocalDateTime.now()
        return Snapshot(
            now, Schedule.slotsOn(blocks, now.toLocalDate()), Schedule.current(blocks, now), Schedule.nextAfter(blocks, now),
            DayStats.load(context, blocks, now.toLocalDate()), Schedule.slotsOn(blocks, now.toLocalDate().plusDays(1)), db.todoDao().all()
        )
    }

    enum class Topic { NOW, SCHEDULE, TOMORROW, TASKS, HABITS, GOALS, PROGRESS }

    suspend fun direct(question: String): String? {
        val topic = topicOf(question) ?: return null
        val s = snapshot()
        return when (topic) {
            Topic.NOW -> nowAnswer(s)
            Topic.SCHEDULE -> if (s.slots.isEmpty()) "Your timetable is empty today. Add blocks in Plan." else "Today:\n" + s.slots.joinToString("\n") { line(it) }
            Topic.TOMORROW -> {
                val due = s.todos.filter { !it.isDone && it.dueAt != null && date(it.dueAt) == s.now.toLocalDate().plusDays(1) }
                listOfNotNull(
                    if (s.tomorrow.isEmpty()) "Nothing in your timetable tomorrow." else "Tomorrow:\n" + s.tomorrow.joinToString("\n") { line(it) },
                    if (due.isEmpty()) null else "Tasks:\n" + due.joinToString("\n") { "• ${it.title}, ${time(it.dueAt!!)}" }
                ).joinToString("\n\n")
            }
            Topic.TASKS -> if (s.stats.openTasks.isEmpty()) "No open tasks for today." else "Open tasks:\n" + s.stats.openTasks.joinToString("\n") { "• ${it.title}" + (it.dueAt?.let { d -> ", " + (if (date(d) == s.now.toLocalDate()) "" else "overdue from ${date(d)}, ") + time(d) } ?: "") }
            Topic.HABITS -> if (s.stats.habitsLeft.isEmpty()) "No habits left for today." else "Habits left today:\n" + s.stats.habitsLeft.joinToString("\n") { "• $it" }
            Topic.GOALS -> if (s.stats.goals.isEmpty()) "You haven't set any goals yet. Add them in Goals." else s.stats.goals.joinToString("\n\n") { g ->
                "${g.title}: ${g.done} of ${g.total} milestones" + (g.next?.let { "\nNext: $it" } ?: if (g.total > 0) "\nAll done." else "")
            }
            Topic.PROGRESS -> buildString {
                append("${s.stats.percent}% today: ${s.stats.done} of ${s.stats.planned} kept.")
                if (s.stats.openTasks.isNotEmpty()) append("\n${s.stats.openTasks.size} tasks still open.")
                if (s.stats.habitsLeft.isNotEmpty()) append("\nHabits left: ${s.stats.habitsLeft.joinToString(", ")}.")
                s.stats.goals.maxByOrNull { it.fraction }?.takeIf { it.done > 0 }?.let { append("\nFurthest along: ${it.title}, ${it.done} of ${it.total} milestones.") }
            }
        }
    }

    private fun nowAnswer(s: Snapshot) = buildString {
        append(s.current?.let { "Right now: ${it.block.title}, until ${it.end.format(hm)}." + (if (it.block.note.isBlank()) "" else "\n${it.block.note}") } ?: "You're free right now.")
        s.next?.let { append("\nNext: ${it.block.title} at ${it.start.format(hm)}" + (if (it.date == s.now.toLocalDate()) "." else " on ${it.date.dayOfWeek.name.lowercase().replaceFirstChar(Char::uppercase)}.")) }
        s.stats.openTasks.firstOrNull { it.dueAt != null }?.let { append("\nMost urgent task: ${it.title}.") }
    }

    private fun line(s: Slot) = "• ${s.start.format(hm)} to ${s.end.format(hm)}  ${s.block.title}"
    private fun date(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    private fun time(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(hm)

    /** Short, because small models lose the thread (and phones the patience) with long prompts. */
    suspend fun systemPrompt(): String {
        val s = snapshot()
        return buildString {
            append("You are the user's personal coach inside their planner app. They are a student and startup founder. Answer the question directly, in plain and practical words, in under 120 words unless asked for more. If you don't know something, say so.\n")
            append("Facts about the user, for when they matter:\n")
            append("- Time: ${s.now.format(DateTimeFormatter.ofPattern("EEEE d MMMM, h:mm a", Locale.ENGLISH))}\n")
            s.current?.let { append("- Doing now: ${it.block.title} until ${it.end.format(hm)}\n") }
            s.next?.let { append("- Next: ${it.block.title} at ${it.start.format(hm)}\n") }
            if (s.stats.openTasks.isNotEmpty()) append("- Open tasks: ${s.stats.openTasks.take(6).joinToString("; ") { it.title.take(60) }}\n")
            s.stats.goals.take(5).forEach { g ->
                append("- Goal: ${g.title.take(60)} (${g.done}/${g.total} milestones" + (g.next?.let { ", next: ${it.take(60)}" } ?: "") + ")")
                if (g.goal.strategy.isNotBlank()) append(". Strategy: ${g.goal.strategy.take(120)}")
                append('\n')
            }
        }
    }

    companion object {
        /** Only clear questions about the plan itself. "How do I reach my goals faster?" is for the model. */
        fun topicOf(question: String): Topic? {
            val q = " " + question.lowercase(Locale.US).replace(Regex("[^a-z0-9 ]"), "").trim() + " "
            fun has(vararg p: String) = p.any { it in q }
            if (q.trim().split(" ").size > 10 || has(" how do ", " how can ", " how to ", " why ", " explain ", " should i learn ", " help me ")) return null
            return when {
                has(" tomorrow ") && has(" what ", " whats ", " plan ", " schedule ", " timetable ", " show ") -> Topic.TOMORROW
                has(" what should i do now ", " what now ", " whats next ", " what is next ", " right now ", " what do i do now ") -> Topic.NOW
                has(" my schedule ", " my timetable ", " time table ", " todays plan ", " my day ", " schedule today ", " plan for today ") -> Topic.SCHEDULE
                has(" my tasks ", " my todos ", " open tasks ", " pending tasks ", " tasks today ", " tasks left ") -> Topic.TASKS
                has(" my habits ", " habits left ") -> Topic.HABITS
                has(" how am i doing ", " my progress ", " my score ") -> Topic.PROGRESS
                has(" my goals ", " my milestones ", " goals going ") -> Topic.GOALS
                else -> null
            }
        }

        private val add = Regex("^(?:please\\s+)?(?:add(?: a)?(?: new)? tasks?:?|remind me(?: to)?|new task:?)\\s+(.+)", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        /** "Add task ..." and "remind me to ..." create tasks from the chat. */
        fun taskRequest(text: String): String? = add.find(text.trim())?.groupValues?.get(1)
    }
}
