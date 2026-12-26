package com.example.voicetodo.ui

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.data.Goal
import com.example.voicetodo.data.Habit
import com.example.voicetodo.data.Milestone
import com.example.voicetodo.data.Starter
import com.example.voicetodo.schedule.Discipline
import com.example.voicetodo.ui.theme.color
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

private fun daysLeft(deadline: Long): String {
    val d = deadline - LocalDate.now().toEpochDay()
    return when { d > 1 -> "$d days left"; d == 1L -> "1 day left"; d == 0L -> "Due today"; else -> "${-d} days over" }
}

@Composable
fun GoalsScreen(hub: HubViewModel, modifier: Modifier = Modifier) {
    var openId by rememberSaveable { mutableLongStateOf(0L) }
    val goals by hub.goals.collectAsStateWithLifecycle()
    BackHandler(openId != 0L) { openId = 0 }
    AnimatedContent(openId, modifier, transitionSpec = {
        val dir = if (targetState != 0L) 1 else -1
        (fadeIn() + slideInHorizontally { dir * it / 10 }) togetherWith fadeOut()
    }, label = "goal") { id ->
        if (id == 0L) GoalList(hub, goals) { openId = it }
        else goals.find { it.id == id }?.let { GoalDetail(hub, it) { openId = 0 } }
    }
}

@Composable
private fun GoalList(hub: HubViewModel, goals: List<Goal>, onOpen: (Long) -> Unit) {
    val milestones by hub.milestones.collectAsStateWithLifecycle()
    val habits by hub.habits.collectAsStateWithLifecycle()
    val logs by hub.habitLogs.collectAsStateWithLifecycle()
    var editGoal by rememberEditing<Goal>()
    var editHabit by rememberEditing<Habit>()
    var picking by remember { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Goals", Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.headlineSmall) }
        if (goals.isEmpty()) item {
            Panel(padding = 20.dp) {
                Text("What are you climbing towards?", style = MaterialTheme.typography.headlineSmall)
                Quiet("Start from ready-made goals for startup, AI, guitar, chess and maths, or write your own. Everything can be edited.", Modifier.padding(vertical = 8.dp))
                Button({ picking = true }) { Text("Pick starter goals") }
            }
        }
        items(goals, key = { it.id }) { g ->
            val ms = milestones.filter { it.goalId == g.id }
            val done = ms.count { it.doneAt != null }
            Panel(Modifier.animateItem(), onClick = { onOpen(g.id) }) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(g.title, style = MaterialTheme.typography.titleLarge)
                        g.deadline?.let { Quiet(daysLeft(it)) }
                    }
                    Text("$done/${ms.size}", style = MaterialTheme.typography.titleLarge, color = g.area.color)
                }
                Meter(if (ms.isEmpty()) 0f else done / ms.size.toFloat(), g.area.color, Modifier.padding(top = 12.dp))
                ms.firstOrNull { it.doneAt == null }?.let { Quiet("Next: ${it.title}", Modifier.padding(top = 10.dp)) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ editGoal = Goal(title = "") }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("  New goal") }
                if (goals.isNotEmpty()) TextButton({ picking = true }) { Text("Starter goals") }
            }
        }

        item { SectionTitle("Habits", Modifier.padding(top = 12.dp)) }
        if (habits.isEmpty()) item {
            Panel {
                Quiet("Small things you do every day. They count towards your daily score.", Modifier.padding(bottom = 8.dp))
                Starter.HABITS.forEach { h ->
                    Row(Modifier.fillMaxWidth().clickable { hub.saveHabit(Habit(title = h)) }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                        Text(h, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        items(habits, key = { "h${it.id}" }) { h ->
            val done = remember(logs, h) { logs.filter { it.habitId == h.id }.map { it.day }.toSet() }
            val today = LocalDate.now()
            val ticked = today.toEpochDay() in done
            val streak = Discipline.streak(h.days, done, today)
            Panel(Modifier.animateItem(), onClick = { editHabit = h }, padding = 8.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tick(ticked, h.title, com.example.voicetodo.data.Area.HEALTH.color) { hub.toggleHabit(h.id, today, !ticked) }
                    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text(h.title, style = MaterialTheme.typography.titleMedium)
                        Quiet(if (streak == 0) "Start a streak today" else if (streak == 1) "1 day streak" else "$streak day streak")
                    }
                    // Last 7 days at a glance.
                    Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        (6L downTo 0L).forEach { back ->
                            val on = today.minusDays(back).toEpochDay() in done
                            androidx.compose.material3.Surface(
                                Modifier.size(8.dp, 20.dp), RoundedCornerShape(4.dp),
                                color = if (on) com.example.voicetodo.data.Area.HEALTH.color else MaterialTheme.colorScheme.surfaceVariant
                            ) {}
                        }
                    }
                }
            }
        }
        item { FilledTonalButton({ editHabit = Habit(title = "") }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text("  New habit") } }
    }

    editGoal?.let { g -> GoalSheet(g, { editGoal = null }, null) { hub.addGoal(it, emptyList()); editGoal = null } }
    editHabit?.let { h ->
        var x by remember(h) { mutableStateOf(h) }
        Sheet(if (h.id == 0L) "New habit" else "Edit habit", { editHabit = null }) {
            Field(x.title, { x = x.copy(title = it) }, "Habit", placeholder = "Deep work before school")
            DayPicker(x.days) { x = x.copy(days = it) }
            SaveRow(x.title.isNotBlank() && x.days != 0, { hub.deleteHabit(h); editHabit = null }.takeIf { h.id != 0L }) { hub.saveHabit(x.copy(title = x.title.trim())); editHabit = null }
        }
    }
    if (picking) {
        var picked by remember { mutableStateOf(Starter.GOALS.filter { s -> goals.none { it.title == s.goal.title } }) }
        Sheet("Starter goals", { picking = false }) {
            Starter.GOALS.forEach { s ->
                val on = s in picked
                Row(Modifier.fillMaxWidth().clickable { picked = if (on) picked - s else picked + s }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, { picked = if (on) picked - s else picked + s })
                    Column { Text(s.goal.title, style = MaterialTheme.typography.titleMedium); Quiet("${s.steps.size} milestones") }
                }
            }
            Button({ hub.starterGoals(picked); picking = false }, Modifier.fillMaxWidth().height(50.dp), enabled = picked.isNotEmpty()) {
                Text(if (picked.size == 1) "Add 1 goal" else "Add ${picked.size} goals")
            }
        }
    }
}

@Composable
private fun GoalSheet(goal: Goal, onClose: () -> Unit, onDelete: (() -> Unit)?, onSave: (Goal) -> Unit) {
    val context = LocalContext.current
    var g by remember { mutableStateOf(goal) }
    Sheet(if (goal.id == 0L) "New goal" else "Edit goal", onClose) {
        Field(g.title, { g = g.copy(title = it) }, "Goal", placeholder = "Launch my startup")
        Field(g.why, { g = g.copy(why = it) }, "Why it matters", lines = 2)
        Field(g.strategy, { g = g.copy(strategy = it) }, "Strategy", placeholder = "How you'll win. What you'll do every week, and what you'll ignore.", lines = 4)
        AreaPicker(g.area) { g = g.copy(area = it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton({
                val d = g.deadline?.let(LocalDate::ofEpochDay) ?: LocalDate.now().plusMonths(3)
                DatePickerDialog(context, { _, y, m, day -> g = g.copy(deadline = LocalDate.of(y, m + 1, day).toEpochDay()) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
            }) { Text(g.deadline?.let { "By ${LocalDate.ofEpochDay(it).format(fmt)}" } ?: "Set a deadline") }
            if (g.deadline != null) TextButton({ g = g.copy(deadline = null) }) { Text("Remove") }
        }
        SaveRow(g.title.isNotBlank(), onDelete) { onSave(g.copy(title = g.title.trim())) }
    }
}

@Composable
private fun GoalDetail(hub: HubViewModel, goal: Goal, onBack: () -> Unit) {
    val all by hub.milestones.collectAsStateWithLifecycle()
    val ms = all.filter { it.goalId == goal.id }
    val done = ms.count { it.doneAt != null }
    var editing by remember { mutableStateOf(false) }
    var editStep by rememberEditing<Milestone>()
    var input by rememberSaveable { mutableStateOf("") }
    fun add() {
        if (input.isBlank()) return
        hub.saveMilestone(Milestone(goalId = goal.id, title = input.trim(), position = (ms.maxOfOrNull { it.position } ?: -1) + 1)); input = ""
    }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to goals") }
                Spacer(Modifier.weight(1f))
                IconButton({ editing = true }) { Icon(Icons.Outlined.Edit, "Edit goal") }
            }
            Text(goal.title, style = MaterialTheme.typography.headlineMedium)
            if (goal.why.isNotBlank()) Text(goal.why, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Meter(if (ms.isEmpty()) 0f else done / ms.size.toFloat(), goal.area.color, Modifier.padding(top = 16.dp), 10.dp)
            Row(Modifier.padding(top = 8.dp)) {
                Quiet("$done of ${ms.size} milestones", Modifier.weight(1f))
                goal.deadline?.let { Quiet(daysLeft(it)) }
            }
        }
        item {
            Panel(onClick = { editing = true }) {
                Text("Strategy", style = MaterialTheme.typography.titleMedium)
                Text(
                    goal.strategy.ifBlank { "Write down how you'll win this." }, Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (goal.strategy.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
            }
        }
        item { SectionTitle("Milestones") }
        items(ms, key = { it.id }) { m ->
            Panel(Modifier.animateItem(), onClick = { editStep = m }, padding = 6.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tick(m.doneAt != null, m.title, goal.area.color) { hub.toggleMilestone(m) }
                    Column(Modifier.weight(1f).padding(6.dp)) {
                        Text(
                            m.title, style = MaterialTheme.typography.titleMedium,
                            color = if (m.doneAt != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            textDecoration = if (m.doneAt != null) TextDecoration.LineThrough else null
                        )
                        m.doneAt?.let { Quiet("Reached ${Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(fmt)}") }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("Add a milestone") }, singleLine = true,
                shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
                trailingIcon = { IconButton(::add, enabled = input.isNotBlank()) { Icon(Icons.Rounded.Add, "Add milestone") } }
            )
        }
    }
    if (editing) GoalSheet(goal, { editing = false }, { editing = false; onBack(); hub.deleteGoal(goal) }) { hub.saveGoal(it); editing = false }
    editStep?.let { m ->
        var t by remember(m) { mutableStateOf(m.title) }
        Sheet("Edit milestone", { editStep = null }) {
            Field(t, { t = it }, "Milestone")
            SaveRow(t.isNotBlank(), { hub.deleteMilestone(m); editStep = null }) { hub.saveMilestone(m.copy(title = t.trim())); editStep = null }
        }
    }
}
