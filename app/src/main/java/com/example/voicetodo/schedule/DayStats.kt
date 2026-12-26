package com.example.voicetodo.schedule

import android.content.Context
import com.example.voicetodo.data.AppDatabase
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.BlockLog
import com.example.voicetodo.data.Goal
import com.example.voicetodo.data.Habit
import com.example.voicetodo.data.HabitLog
import com.example.voicetodo.data.Milestone
import com.example.voicetodo.data.Table
import com.example.voicetodo.data.Todo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class GoalLine(val goal: Goal, val done: Int, val total: Int, val next: String?) {
    val title get() = goal.title
    val fraction get() = if (total == 0) 0f else done.toFloat() / total
}

/** Everything that counts towards a single day. Shared by the Today screen, the notification and the AI. */
data class DayStats(
    val planned: Int,
    val done: Int,
    val openTasks: List<Todo>,
    val doneTasks: List<Todo>,
    val doneBlocks: Set<Long>,
    val doneHabits: Set<Long>,
    val habitsLeft: List<String>,
    val goals: List<GoalLine>
) {
    val percent get() = Discipline.percent(done, planned)

    companion object {
        val EMPTY = DayStats(0, 0, emptyList(), emptyList(), emptySet(), emptySet(), emptyList(), emptyList())

        private fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

        fun of(
            date: LocalDate, blocks: List<Block>, blockLogs: List<BlockLog>, habits: List<Habit>, habitLogs: List<HabitLog>,
            todos: List<Todo>, goals: List<Goal>, milestones: List<Milestone>
        ): DayStats {
            val d = date.toEpochDay()
            val mine = Schedule.slotsOn(blocks, date).filter { it.block.kind == Table.MY_DAY }
            val blockIds = blockLogs.filter { it.day == d }.map { it.blockId }.toSet()
            val due = habits.filter { Schedule.runsOn(it.days, date.dayOfWeek) }
            val habitIds = habitLogs.filter { it.day == d }.map { it.habitId }.toSet()
            // Overdue and today's tasks, plus undated ones on the list (undated don't lower the score).
            val open = todos.filter { !it.isDone && (it.dueAt == null || !day(it.dueAt).isAfter(date)) }
            val finished = todos.filter { it.doneAt != null && day(it.doneAt) == date }
            val byGoal = milestones.groupBy { it.goalId }
            return DayStats(
                planned = mine.size + due.size + open.count { it.dueAt != null } + finished.size,
                done = mine.count { it.block.id in blockIds } + due.count { it.id in habitIds } + finished.size,
                openTasks = open, doneTasks = finished, doneBlocks = blockIds, doneHabits = habitIds,
                habitsLeft = due.filter { it.id !in habitIds }.map { it.title },
                goals = goals.map { g ->
                    val ms = byGoal[g.id].orEmpty()
                    GoalLine(g, ms.count { it.doneAt != null }, ms.size, ms.firstOrNull { it.doneAt == null }?.title)
                }
            )
        }

        suspend fun load(context: Context, blocks: List<Block>, date: LocalDate): DayStats {
            val db = AppDatabase.get(context)
            val hub = db.hubDao()
            val d = date.toEpochDay()
            return of(date, blocks, hub.blockLogsOn(d), hub.habitsNow(), hub.habitLogsOn(d), db.todoDao().all(),
                hub.goalsNow(), hub.milestonesNow())
        }
    }
}
