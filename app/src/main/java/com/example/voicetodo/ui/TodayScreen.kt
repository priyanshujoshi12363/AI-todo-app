package com.example.voicetodo.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.data.Area
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.Table
import com.example.voicetodo.data.Todo
import com.example.voicetodo.schedule.Discipline
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.Slot
import com.example.voicetodo.ui.theme.color
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
private val slotFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

@Composable
fun TodayScreen(
    hub: HubViewModel,
    onToggleTask: (Todo) -> Unit,
    onOpenPlan: (Int) -> Unit,
    onOpenGoals: () -> Unit,
    onPractice: () -> Unit,
    onRest: () -> Unit,
    onNotes: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stats by hub.stats.collectAsStateWithLifecycle()
    val blocks by hub.activeBlocks.collectAsStateWithLifecycle()
    val week by hub.week.collectAsStateWithLifecycle()
    val habits by hub.habits.collectAsStateWithLifecycle()
    val logs by hub.habitLogs.collectAsStateWithLifecycle()
    val minute by rememberNow(everyMinute = true)
    val today = minute.toLocalDate()

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "head") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(minute.format(dateFmt), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                IconButton(onNotes) { Icon(Icons.Outlined.EditNote, "Notes") }
                IconButton(onSettings) { Icon(Icons.Outlined.Settings, "Settings") }
            }
        }
        val s = stats ?: return@LazyColumn

        item(key = "now") {
            NowPanel(blocks, s.doneBlocks, minute, onOpenPlan = { onOpenPlan(0) }, onIdea = onNotes) { slot ->
                hub.toggleBlock(slot.block.id, slot.date, true)
            }
        }

        item(key = "score") {
            Panel {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("${s.percent}%", style = MaterialTheme.typography.displayMedium)
                        Quiet(if (s.planned == 0) "Nothing planned yet" else "${s.done} of ${s.planned} kept today")
                    }
                    Ridge(week, Modifier.weight(1.5f).height(96.dp))
                }
            }
        }

        item(key = "tasks") {
            Panel {
                SectionTitle("Tasks") { TextButton({ onOpenPlan(2) }) { Text("All") } }
                if (s.openTasks.isEmpty()) {
                    Quiet(if (s.doneTasks.isEmpty()) "Tap the mic and say “tomorrow finish the deck and call papa”." else "All clear for today.", Modifier.padding(bottom = 4.dp))
                }
                s.openTasks.take(5).forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tick(false, "Complete ${t.title}") { onToggleTask(t) }
                        Text(t.title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        t.dueAt?.let { DueText(it) }
                    }
                }
            }
        }

        val due = habits.filter { Schedule.runsOn(it.days, today.dayOfWeek) }
        if (due.isNotEmpty()) item(key = "habits") {
            Panel {
                SectionTitle("Habits") { TextButton(onOpenGoals) { Text("Edit") } }
                due.forEach { h ->
                    val done = h.id in s.doneHabits
                    val streak = remember(logs, h, today) {
                        Discipline.streak(h.days, logs.filter { it.habitId == h.id }.map { it.day }.toSet(), today)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tick(done, h.title, Area.HEALTH.color) { hub.toggleHabit(h.id, today, !done) }
                        Text(h.title, Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.bodyLarge)
                        if (streak > 0) Quiet(if (streak == 1) "1 day" else "$streak days")
                    }
                }
            }
        }

        item(key = "goals") {
            Panel(onClick = onOpenGoals) {
                SectionTitle("Goals")
                if (s.goals.isEmpty()) Quiet("Set the goals this plan is for.", Modifier.padding(bottom = 4.dp))
                s.goals.forEach { g ->
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text("${g.done}/${g.total}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Meter(g.fraction, g.goal.area.color)
                        g.next?.let { Quiet("Next: $it") }
                    }
                }
            }
        }

        item(key = "shortcuts") {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Shortcut(Icons.Outlined.Extension, "Solve one", "Maths, AI or chess", Modifier.weight(1f), onPractice)
                Shortcut(Icons.Outlined.SelfImprovement, "Take a break", "Timed, with videos", Modifier.weight(1f), onRest)
            }
        }
    }
}

@Composable
private fun Shortcut(icon: ImageVector, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier, onClick) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(title, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleMedium)
        Quiet(sub)
    }
}

@Composable
private fun NowPanel(
    blocks: List<Block>, done: Set<Long>, minute: LocalDateTime, onOpenPlan: () -> Unit, onIdea: () -> Unit, onDone: (Slot) -> Unit
) {
    val tick = rememberNow()
    // Recompose the panel only when the block changes; the clock text reads the tick itself.
    val current by remember(blocks) { derivedStateOf { Schedule.current(blocks, tick.value) } }
    val next by remember(blocks) { derivedStateOf { Schedule.nextAfter(blocks, tick.value) } }

    Panel(onClick = onOpenPlan, padding = 20.dp) {
        if (blocks.isEmpty()) {
            Text("Design your day", style = MaterialTheme.typography.headlineMedium)
            Quiet("Add your timetable and your phone will vibrate when each block starts.", Modifier.padding(vertical = 8.dp))
            Button(onOpenPlan) { Text("Set up timetable") }
            return@Panel
        }
        val slot = current
        if (slot != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Quiet("Now, until ${slot.end.format(slotFmt).lowercase()}")
                    Text(slot.block.title, style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                CountdownRing(slot) { tick.value }
            }
            if (slot.block.note.isNotBlank()) Quiet(slot.block.note, Modifier.padding(top = 6.dp))
            if (slot.block.id < 0) FilledTonalButton(onIdea, Modifier.padding(top = 12.dp)) { Text("Write an idea") }
            AnimatedVisibility(slot.block.id > 0 && slot.block.kind == Table.MY_DAY && slot.block.id !in done) {
                FilledTonalButton({ onDone(slot) }, Modifier.padding(top = 12.dp)) { Text("Mark done") }
            }
        } else {
            Quiet("Now")
            Text("Free time", style = MaterialTheme.typography.headlineMedium)
        }
        Ribbon(blocks, minute, Modifier.padding(top = 18.dp))
        next?.let {
            val day = if (it.date == minute.toLocalDate()) "" else it.start.format(DateTimeFormatter.ofPattern("EEE ", Locale.ENGLISH))
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(it.block.area.color))
                Text("Next: ${it.block.title}", Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Quiet(day + it.start.format(slotFmt).lowercase())
            }
        }
    }
}

@Composable
private fun CountdownRing(slot: Slot, now: () -> LocalDateTime) {
    val color = slot.block.area.color
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val total = Duration.between(slot.start, slot.end).seconds.toFloat()
            val left = Duration.between(now(), slot.end).seconds.coerceAtLeast(0) / total
            val w = 9.dp.toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(w))
            drawArc(color, -90f, 360f * left, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        val left = Duration.between(now(), slot.end).seconds.coerceAtLeast(0)
        val text = if (left >= 3600) "%d:%02d:%02d".format(left / 3600, left / 60 % 60, left % 60) else "%d:%02d".format(left / 60, left % 60)
        Text(text, style = if (left >= 3600) MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum") else MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
    }
}

/** The whole day on one strip, midnight to midnight, with a needle at the present. */
@Composable
private fun Ribbon(blocks: List<Block>, now: LocalDateTime, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val today = now.toLocalDate()
    val slots = remember(blocks, today) {
        // School periods sit on top of the general plan.
        (Schedule.slotsOn(blocks, today.minusDays(1)) + Schedule.slotsOn(blocks, today)).sortedBy { it.block.kind == Table.SCHOOL }
    }
    val colors = Area.entries.associateWith { it.color }
    val dayStart = today.atStartOfDay()
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(30.dp).semantics { contentDescription = "Today's timetable" }) {
            val barTop = 4.dp.toPx(); val barH = size.height - barTop * 2
            fun x(t: LocalDateTime) = (Duration.between(dayStart, t).toMinutes() / 1440f).coerceIn(0f, 1f) * size.width
            drawRoundRect(scheme.surfaceVariant, Offset(0f, barTop), Size(size.width, barH), CornerRadius(6.dp.toPx()))
            slots.forEach {
                val a = x(it.start); val b = x(it.end)
                if (b > a) drawRoundRect(
                    colors.getValue(it.block.area), Offset(a + 1.dp.toPx(), barTop),
                    Size((b - a - 2.dp.toPx()).coerceAtLeast(2f), barH), CornerRadius(4.dp.toPx()),
                    alpha = if (it.end.isBefore(now)) 0.35f else 1f
                )
            }
            val nx = x(now)
            drawLine(scheme.surface, Offset(nx, 0f), Offset(nx, size.height), 7.dp.toPx(), StrokeCap.Round)
            drawLine(scheme.onSurface, Offset(nx, 0f), Offset(nx, size.height), 3.dp.toPx(), StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            listOf("12 am", "6 am", "12 pm", "6 pm").forEach {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

/** The last seven days as a ridge line; today's peak carries the sun. */
@Composable
private fun Ridge(week: List<Pair<LocalDate, Int>>, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val desc = week.joinToString { "${it.first.dayOfWeek.name.lowercase()} ${it.second} percent" }
    Column(modifier.semantics { contentDescription = "Last seven days: $desc" }) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            if (week.size < 2) return@Canvas
            val top = 10.dp.toPx(); val step = size.width / week.size
            val pts = week.mapIndexed { i, (_, p) -> Offset(step * (i + 0.5f), size.height - 3.dp.toPx() - (size.height - top - 3.dp.toPx()) * p / 100f) }
            val line = Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }
            val area = Path().apply { addPath(line); lineTo(pts.last().x, size.height); lineTo(pts[0].x, size.height); close() }
            drawPath(area, Brush.verticalGradient(listOf(scheme.secondaryContainer, scheme.surface)))
            drawPath(line, scheme.secondary, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawCircle(scheme.surface, 8.dp.toPx(), pts.last())
            drawCircle(scheme.primary, 6.dp.toPx(), pts.last())
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            week.forEach { (d, _) ->
                Text(
                    DAY_LETTERS[d.dayOfWeek.value - 1], Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant
                )
            }
        }
    }
}
