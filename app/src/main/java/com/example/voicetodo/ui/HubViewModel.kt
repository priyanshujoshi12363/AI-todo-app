package com.example.voicetodo.ui

import kotlinx.coroutines.flow.MutableStateFlow
import android.net.Uri
import android.util.Log
import com.example.voicetodo.schedule.TimetableGrid
import com.example.voicetodo.schedule.TimetableReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicetodo.data.*
import com.example.voicetodo.notify.LiveHub
import com.example.voicetodo.schedule.DayStats
import com.example.voicetodo.schedule.Discipline
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.TimetableImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Timetable, goals, habits and the day's numbers. */
class HubViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).hubDao()
    private val todoDao = AppDatabase.get(app).todoDao()
    val prefs = Prefs.get(app)

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    /** Rolls over at midnight while the app stays open. */
    private val today: Flow<LocalDate> = flow { while (true) { emit(LocalDate.now()); delay(15_000) } }.distinctUntilChanged()

    val blocks = dao.blocks().state(emptyList())
    val activeBlocks = combine(dao.blocks(), prefs.schoolOn) { b, on -> LiveHub.active(b, on) }.state(emptyList())
    private val blockLogs = dao.blockLogs(LocalDate.now().toEpochDay() - 7)
    val goals = dao.goals().state(emptyList())
    val milestones = dao.milestones().state(emptyList())
    val habits = dao.habits().state(emptyList())
    val habitLogs = dao.habitLogs().state(emptyList())

    private data class Core(val date: LocalDate, val blocks: List<Block>, val logs: List<BlockLog>, val habits: List<Habit>, val habitLogs: List<HabitLog>)

    private val core = combine(today, combine(dao.blocks(), prefs.schoolOn) { b, on -> LiveHub.active(b, on) }, blockLogs, dao.habits(), dao.habitLogs(), ::Core)

    /** null until the first load, so the UI doesn't flash an empty state. */
    val stats: StateFlow<DayStats?> = combine(core, todoDao.observeAll(), dao.goals(), dao.milestones()) { c, t, g, m ->
        DayStats.of(c.date, c.blocks, c.logs, c.habits, c.habitLogs, t, g, m)
    }.state(null)

    /** Percent of blocks and habits kept on each of the last 7 days, oldest first. */
    val week: StateFlow<List<Pair<LocalDate, Int>>> = core.let { flow ->
        combine(flow, today) { c, _ ->
            (6L downTo 0L).map { back ->
                val d = c.date.minusDays(back)
                val mine = Schedule.slotsOn(c.blocks, d).filter { it.block.kind == Table.MY_DAY }
                val due = c.habits.filter { Schedule.runsOn(it.days, d.dayOfWeek) }
                val e = d.toEpochDay()
                val done = mine.count { s -> c.logs.any { it.blockId == s.block.id && it.day == e } } +
                    due.count { h -> c.habitLogs.any { it.habitId == h.id && it.day == e } }
                d to Discipline.percent(done, mine.size + due.size)
            }
        }
    }.state(emptyList())

    private fun io(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    /** The timetable as it was before the last change, with a line saying what changed. */
    data class PlanUndo(val text: String, val kind: Table, val before: List<Block>)
    val planUndo = MutableStateFlow<PlanUndo?>(null)
    fun editPlan(kind: Table, text: String?, splitFrom: Long? = null, change: (List<Block>) -> List<Block>) = io {
        val before = dao.editTable(kind, splitFrom, change)
        planUndo.value = text?.let { PlanUndo(it, kind, before) }
    }
    fun undoPlan() { val u = planUndo.value ?: return; planUndo.value = null; io { dao.replaceTable(u.kind, u.before) } }
    fun saveBlock(b: Block) = io { planUndo.value = null; dao.save(b) }
    fun toggleBlock(id: Long, day: LocalDate, done: Boolean) = io {
        if (done) dao.log(BlockLog(id, day.toEpochDay())) else dao.unlogBlock(id, day.toEpochDay())
    }
    fun importTable(blocks: List<Block>, replace: Table?) = io {
        planUndo.value = null
        if (replace != null) dao.clearTable(replace)
        dao.insertBlocks(blocks)
    }
    suspend fun readTimetable(uri: Uri): Result<TimetableGrid.Result> = withContext(Dispatchers.Default) {
        try { Result.success(TimetableReader.read(getApplication(), uri)) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Log.w("Timetable", "Couldn't read the file", e); Result.failure(e) }
    }
    /** Returns the previous school timetable, so it can be put back. */
    suspend fun replaceSchool(blocks: List<Block>): List<Block> { planUndo.value = null; prefs.setSchool(true); return withContext(Dispatchers.IO) { dao.replaceTable(Table.SCHOOL, blocks) } }
    fun restoreSchool(old: List<Block>) = io { dao.replaceTable(Table.SCHOOL, old) }
    fun starterDay() = io { dao.insertBlocks(TimetableImport.parse(Starter.DAY, Table.MY_DAY).blocks) }

    fun saveGoal(g: Goal) = io { dao.save(g) }
    fun deleteGoal(g: Goal) = io { dao.deleteMilestonesOf(g.id); dao.deleteGoal(g.id) }
    fun addGoal(g: Goal, steps: List<String>) = io { insertGoal(g, steps) }
    private suspend fun insertGoal(g: Goal, steps: List<String>) {
        val id = dao.insert(g)
        dao.insertMilestones(steps.mapIndexed { i, t -> Milestone(goalId = id, title = t, position = i) })
    }
    fun starterGoals(picked: List<Starter.GoalSeed>) = io {
        val now = System.currentTimeMillis()
        picked.forEachIndexed { i, s -> insertGoal(s.goal.copy(createdAt = now + i), s.steps) }
    }
    fun saveMilestone(m: Milestone) = io { dao.save(m) }
    fun toggleMilestone(m: Milestone) = saveMilestone(m.copy(doneAt = if (m.doneAt == null) System.currentTimeMillis() else null))
    fun deleteMilestone(m: Milestone) = io { dao.deleteMilestone(m.id) }

    fun saveHabit(h: Habit) = io { dao.save(h) }
    fun deleteHabit(h: Habit) = io { dao.deleteHabitLogs(h.id); dao.deleteHabit(h.id) }
    fun toggleHabit(id: Long, day: LocalDate, done: Boolean) = io {
        if (done) dao.log(HabitLog(id, day.toEpochDay())) else dao.unlogHabit(id, day.toEpochDay())
    }
}
