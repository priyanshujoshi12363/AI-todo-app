package com.example.voicetodo.ui

import com.example.voicetodo.practice.Frontier
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.data.Problem
import com.example.voicetodo.data.ProblemKind
import com.example.voicetodo.practice.ProblemBank
import java.time.LocalDate

private val DIFFICULTY = listOf("Warm-up", "Hard", "Brutal")

@Composable
fun PracticeScreen(vm: PracticeViewModel, modifier: Modifier = Modifier) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val today by vm.solvedToday.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Pills(listOf(0, 1, 2, 3), section, { listOf("Chess", "Maths", "AI", "Advanced")[it] }, Modifier.weight(1f)) { section = it }
            Quiet("$today today")
        }
        when (section) {
            0 -> ChessTrainer(vm)
            else -> ProblemList(vm, ProblemKind.entries[section - 1])
        }
    }
}

@Composable
private fun ChessTrainer(vm: PracticeViewModel) {
    val solves by vm.solves.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.startChess() }
    LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Pills(Level.entries, vm.level, { it.label }) { vm.next(it) } }
        val p = vm.puzzle; val pos = vm.position
        if (p != null && pos != null) {
            item {
                val side = if (p.solverIsWhite) "white" else "black"
                Text(
                    when (vm.state) {
                        ChessState.SOLVED -> "Solved"
                        ChessState.SHOWN -> "That's the line"
                        ChessState.WRONG -> "Not that one. Try again"
                        else -> "Find the best move for $side"
                    }, style = MaterialTheme.typography.titleLarge
                )
                Quiet(if (vm.state == ChessState.SOLVED || vm.state == ChessState.SHOWN) "Rated ${p.rating}. " + p.themes.joinToString(", ") { spaced(it) } else "Rated ${p.rating}")
            }
            item {
                ChessBoard(pos, p.solverIsWhite, vm.lastMove, vm.hintSquare, vm.state == ChessState.YOUR_MOVE || vm.state == ChessState.WRONG, vm::tryMove)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (vm.state == ChessState.SOLVED || vm.state == ChessState.SHOWN) {
                        Button({ vm.next() }) { Text("Next puzzle") }
                        TextButton(vm::retry) { Text("Replay") }
                    } else {
                        FilledTonalButton(vm::hint) { Text("Hint") }
                        TextButton(vm::showSolution) { Text("Show solution") }
                        TextButton({ vm.next() }) { Text("Skip") }
                    }
                }
            }
            item { Quiet("${solves.size} puzzles solved, ${solves.count { it.clean }} without help. Puzzles from Lichess.") }
        }
    }
}

private fun spaced(theme: String) = theme.replace(Regex("([A-Z]|\\d+)")) { " " + it.value.lowercase() }

@Composable
private fun ProblemList(vm: PracticeViewModel, kind: ProblemKind) {
    val all by vm.problems.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by rememberEditing<Problem>()
    val list = (all ?: return).filter { it.kind == kind }
    // Problems solved today stay in the draw, so today's pick doesn't change once it's solved.
    val midnight = remember { LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }
    val todo = list.filter { it.solvedAt == null || it.solvedAt >= midnight }
    val daily = remember(todo.map { it.id }) {
        val day = LocalDate.now()
        (todo.ifEmpty { list }).let { l -> if (l.isEmpty()) null else l[(day.toEpochDay() % l.size).toInt()].id }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.find { it.id == daily }?.let { p ->
            item(key = "daily") { ProblemCard(p, "Today's problem", true, vm, { editing = p }) {} }
        }
        item(key = "all") { SectionTitle("All problems") { Quiet("${list.count { it.solvedAt != null }} of ${list.size} solved") } }
        items(list.filter { it.id != daily }.sortedBy { it.solvedAt != null }, key = { it.id }) { p ->
            ProblemCard(p, if (kind == ProblemKind.ADVANCED) "AI and the real world" else DIFFICULTY[(p.difficulty - 1).coerceIn(0, 2)], open == p.id, vm, { editing = p }) { open = if (open == p.id) null else p.id }
        }
        if (kind == ProblemKind.ADVANCED) {
            item(key = "unsolved") { SectionTitle("Nobody has solved these") }
            items(Frontier.UNSOLVED, key = { it.title }) { u ->
                var more by rememberSaveable(u.title) { mutableStateOf(false) }
                Panel(onClick = { more = !more }) {
                    Text(u.title, style = MaterialTheme.typography.titleLarge)
                    Text(u.question, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
                    AnimatedVisibility(more) {
                        Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Why it matters: ${u.matters}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Start here: ${u.start}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(key = "add") {
            FilledTonalButton({ editing = Problem(kind = kind, title = "", question = "") }) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("  Add your own")
            }
        }
    }
    editing?.let { p ->
        var x by remember(p) { mutableStateOf(p) }
        Sheet(if (p.id == 0L) "New problem" else "Edit problem", { editing = null }) {
            Field(x.title, { x = x.copy(title = it) }, "Title")
            Field(x.question, { x = x.copy(question = it) }, "Question", lines = 4)
            Field(x.answer, { x = x.copy(answer = it) }, "Answer (leave blank to mark it yourself)")
            Field(x.hint, { x = x.copy(hint = it) }, "Hint")
            Field(x.solution, { x = x.copy(solution = it) }, "Solution", lines = 3)
            Pills(listOf(1, 2, 3), x.difficulty, { DIFFICULTY[it - 1] }) { x = x.copy(difficulty = it) }
            SaveRow(x.title.isNotBlank() && x.question.isNotBlank(), { vm.delete(p); editing = null }.takeIf { p.id != 0L }) { vm.save(x); editing = null }
        }
    }
}

@Composable
private fun ProblemCard(p: Problem, label: String, open: Boolean, vm: PracticeViewModel, onEdit: () -> Unit, onOpen: () -> Unit) {
    var answer by rememberSaveable(p.id) { mutableStateOf("") }
    var wrong by rememberSaveable(p.id) { mutableStateOf(false) }
    var hint by rememberSaveable(p.id) { mutableStateOf(false) }
    var solution by rememberSaveable(p.id) { mutableStateOf(false) }
    fun check() { if (answer.isNotBlank()) { if (ProblemBank.isCorrect(answer, p.answer)) { wrong = false; vm.markSolved(p) } else wrong = true } }

    Panel(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Quiet(label); Text(p.title, style = MaterialTheme.typography.titleLarge) }
            if (p.solvedAt != null) Icon(Icons.Rounded.CheckCircle, "Solved")
            if (open) IconButton(onEdit) { Icon(Icons.Outlined.Edit, "Edit problem") }
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(p.question, style = MaterialTheme.typography.bodyLarge)
                if (hint && p.hint.isNotBlank()) Quiet("Hint: ${p.hint}")
                if (p.solvedAt != null) {
                    if (p.answer.isNotBlank()) Text("Answer: ${p.answer}", style = MaterialTheme.typography.titleMedium)
                    if (p.solution.isNotBlank()) Text(p.solution, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton({ vm.save(p.copy(solvedAt = null)); answer = ""; solution = false; hint = false }) { Text("Solve again") }
                } else {
                    if (p.answer.isNotBlank()) OutlinedTextField(
                        answer, { answer = it; wrong = false }, Modifier.fillMaxWidth(), label = { Text("Your answer") }, singleLine = true,
                        isError = wrong, supportingText = if (wrong) { { Text("Not quite. Check your working.") } } else null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { check() }
                    )
                    AnimatedVisibility(solution) {
                        Text((if (p.answer.isNotBlank()) "Answer: ${p.answer}. " else "") + p.solution, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (p.answer.isNotBlank()) Button(::check, enabled = answer.isNotBlank()) { Text("Check") }
                        else Button({ vm.markSolved(p) }) { Text("I solved it") }
                        if (!hint && p.hint.isNotBlank()) TextButton({ hint = true }) { Text("Hint") }
                        if (!solution) TextButton({ solution = true }) { Text("Give up") }
                    }
                }
            }
        }
    }
}
