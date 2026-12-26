package com.example.voicetodo.ui

import com.example.voicetodo.practice.Frontier
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.voicetodo.data.AppDatabase
import com.example.voicetodo.data.ChessSolve
import com.example.voicetodo.data.Problem
import com.example.voicetodo.practice.ChessPuzzle
import com.example.voicetodo.practice.Move
import com.example.voicetodo.practice.Position
import com.example.voicetodo.practice.ProblemBank
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class Level(val label: String, val range: IntRange) {
    EASY("Easy", 0..1299), MEDIUM("Medium", 1300..1699), HARD("Hard", 1700..2099), EXPERT("Expert", 2100..4000)
}

enum class ChessState { WAITING, YOUR_MOVE, WRONG, SOLVED, SHOWN }

class PracticeViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).hubDao()

    /** null until loaded. */
    val problems: StateFlow<List<Problem>?> = dao.problems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val solves = dao.chessSolves().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Solving anything today earns a guilt-free break. */
    val solvedToday = combine(dao.problems(), dao.chessSolves()) { p, c ->
        val today = LocalDate.now()
        fun isToday(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate() == today
        p.count { it.solvedAt != null && isToday(it.solvedAt) } + c.count { isToday(it.solvedAt) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val sp = app.getSharedPreferences("hub", 0)
            // A flag, not a count: deleting every problem shouldn't bring them back.
            if (!sp.getBoolean("problems", false)) {
                if (dao.problemCount() == 0) dao.insertProblems(ProblemBank.ALL)
                sp.edit().putBoolean("problems", true).apply()
            }
            if (!sp.getBoolean("advanced", false)) {
                dao.insertProblems(Frontier.ALL)
                sp.edit().putBoolean("advanced", true).apply()
            }
        }
    }

    fun save(p: Problem) = viewModelScope.launch { dao.save(p) }
    fun delete(p: Problem) = viewModelScope.launch { dao.deleteProblem(p.id) }
    fun markSolved(p: Problem) { if (p.solvedAt == null) save(p.copy(solvedAt = System.currentTimeMillis())) }

    // --- chess ---
    private var all: List<ChessPuzzle> = emptyList()
    var level by mutableStateOf(Level.EASY); private set
    var puzzle by mutableStateOf<ChessPuzzle?>(null); private set
    var position by mutableStateOf<Position?>(null); private set
    var lastMove by mutableStateOf<Move?>(null); private set
    var state by mutableStateOf(ChessState.WAITING); private set
    var hintSquare by mutableStateOf<Int?>(null); private set
    private var step = 0
    private var clean = true
    private var job: Job? = null

    fun startChess() { if (puzzle == null) next(level) }

    fun next(newLevel: Level = level) {
        level = newLevel
        job?.cancel()
        job = viewModelScope.launch {
            if (all.isEmpty()) all = withContext(Dispatchers.IO) { load() }
            val done = dao.chessSolves().first().map { it.puzzleId }.toSet()
            val band = all.filter { it.rating in newLevel.range }
            val current = puzzle?.id
            val pool = band.filter { it.id !in done && it.id != current }.ifEmpty { band.filter { it.id != current } }
            begin(pool.random())
        }
    }

    fun retry() { puzzle?.let { p -> job?.cancel(); job = viewModelScope.launch { begin(p) } } }

    private suspend fun begin(p: ChessPuzzle) {
        puzzle = p; position = Position.fromFen(p.fen); lastMove = null; hintSquare = null
        step = 0; clean = true; state = ChessState.WAITING
        delay(700)
        advance()
        state = ChessState.YOUR_MOVE
    }

    private fun advance() {
        val m = puzzle!!.moves[step++]
        position = position!!.play(m); lastMove = m
    }

    fun tryMove(m: Move) {
        val p = puzzle ?: return
        if (state != ChessState.YOUR_MOVE && state != ChessState.WRONG) return
        val before = position!!; val prev = lastMove
        val after = before.play(m)
        hintSquare = null
        job = viewModelScope.launch {
            // Any mate ends the puzzle, even if it isn't the listed one.
            if (m == p.moves[step] || after.isMate) {
                position = after; lastMove = m; step++
                if (after.isMate || step >= p.moves.size) {
                    state = ChessState.SOLVED
                    dao.log(ChessSolve(p.id, System.currentTimeMillis(), clean))
                } else {
                    state = ChessState.WAITING
                    delay(450); advance(); state = ChessState.YOUR_MOVE
                }
            } else {
                clean = false
                position = after; lastMove = m; state = ChessState.WAITING
                delay(450)
                position = before; lastMove = prev; state = ChessState.WRONG
            }
        }
    }

    fun hint() { clean = false; hintSquare = puzzle?.moves?.getOrNull(step)?.from }

    fun showSolution() {
        val p = puzzle ?: return
        job?.cancel(); hintSquare = null; clean = false; state = ChessState.WAITING
        job = viewModelScope.launch {
            while (step < p.moves.size) { advance(); delay(800) }
            state = ChessState.SHOWN
        }
    }

    private fun load(): List<ChessPuzzle> {
        val arr = JSONArray(getApplication<Application>().assets.open("chess.json").bufferedReader().use { it.readText() })
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i); val t = o.getJSONArray("themes")
            ChessPuzzle(o.getString("id"), o.getString("fen"), o.getString("moves").split(" ").map(Move::parse),
                o.getInt("rating"), (0 until t.length()).map(t::getString))
        }
    }
}
