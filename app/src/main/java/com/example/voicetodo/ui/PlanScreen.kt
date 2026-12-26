package com.example.voicetodo.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.UploadFile
import com.example.voicetodo.schedule.Slot
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.data.Area
import com.example.voicetodo.data.Block
import com.example.voicetodo.data.Table
import com.example.voicetodo.schedule.DayEdit
import com.example.voicetodo.schedule.Schedule
import com.example.voicetodo.schedule.TimetableImport
import com.example.voicetodo.ui.theme.color
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun PlanScreen(
    hub: HubViewModel, section: Int, onSection: (Int) -> Unit,
    tasks: @Composable (Modifier) -> Unit, onIdea: () -> Unit, modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize()) {
        Pills(listOf(0, 1, 2), section, { listOf("My day", "School", "Tasks")[it] }, Modifier.padding(16.dp, 12.dp, 16.dp, 8.dp), onSection)
        if (section == 2) tasks(Modifier.weight(1f))
        else TimetableView(hub, if (section == 0) Table.MY_DAY else Table.SCHOOL, onIdea, Modifier.weight(1f))
    }
}

@Composable
private fun TimetableView(hub: HubViewModel, kind: Table, onIdea: () -> Unit, modifier: Modifier) {
    var upload by rememberSaveable { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) upload = it }
    fun choose() = picker.launch(arrayOf("application/pdf", "image/*"))
    val all by hub.blocks.collectAsStateWithLifecycle()
    val stats by hub.stats.collectAsStateWithLifecycle()
    val schoolOn by hub.prefs.schoolOn.collectAsStateWithLifecycle()
    val now by rememberNow(everyMinute = true)
    val today = now.toLocalDate()
    var dow by rememberSaveable { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var editing by rememberEditing<Block>()
    var copying by rememberEditing<Block>()
    var copyingDay by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val undo by hub.planUndo.collectAsStateWithLifecycle()
    LaunchedEffect(undo) { if (undo != null) { delay(12_000); hub.planUndo.value = null } }
    val dayBit = 1 shl (dow - 1)
    val dayName = DAY_NAMES[dow - 1]

    val blocks = all.filter { it.kind == kind }
    val date = today.plusDays(((dow - today.dayOfWeek.value) + 7L) % 7)
    val slots = Schedule.slotsOn(blocks, date)
    val active by hub.activeBlocks.collectAsStateWithLifecycle()
    // School shows the timetable alone. My day shows the hours at school as one stretch.
    val shown = remember(slots, active, date, kind) {
        if (kind == Table.SCHOOL) slots
        else (Schedule.slotsOn(active, date).filter { it.block.kind == Table.MY_DAY } + listOfNotNull(Schedule.schoolHours(active, date))).sortedBy { it.start }
    }
    val template = Block(title = "", startMin = 9 * 60, endMin = 10 * 60, kind = kind,
        days = dayBit, area = if (kind == Table.SCHOOL) Area.SCHOOL else Area.BUILD)

    LazyColumn(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 104.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "days") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DAY_LETTERS.forEachIndexed { i, l ->
                    val on = dow == i + 1
                    val scheme = MaterialTheme.colorScheme
                    Column(
                        Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) scheme.primary else scheme.background)
                            .clickable { dow = i + 1 }.size(46.dp, 52.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Text(l, color = if (on) scheme.onPrimary else scheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                        if (today.dayOfWeek.value == i + 1) Box(
                            Modifier.padding(top = 3.dp).size(5.dp).clip(CircleShape).background(if (on) scheme.onPrimary else scheme.primary)
                        )
                    }
                }
            }
        }
        undo?.takeIf { it.kind == kind }?.let { u ->
            item(key = "undo") {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(u.text, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    TextButton(hub::undoPlan) { Text("Undo") }
                }
            }
        }
        if (slots.isNotEmpty()) item(key = "day") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton({ copyingDay = true }) { Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)); Text("  Copy day") }
                TextButton({ hub.editPlan(kind, "$dayName cleared") { DayEdit.clear(it, dayBit) } }) { Text("Clear") }
            }
        }
        if (kind == Table.SCHOOL && blocks.isNotEmpty()) item(key = "holiday") {
            SwitchRow("School is on", "Turn off in the holidays to pause these alarms", schoolOn, hub.prefs::setSchool)
        }
        if (blocks.isEmpty()) item(key = "empty") {
            Panel(padding = 20.dp) {
                Text(
                    if (kind == Table.SCHOOL) "Add your school timetable" else "Plan the day you want",
                    style = MaterialTheme.typography.headlineSmall
                )
                Quiet(
                    if (kind == Table.SCHOOL) "Upload the PDF or a photo of it. Your phone then vibrates at the start of each class, and My day shows that time as thinking and learning."
                    else "Each block can vibrate when it starts. Begin with a ready-made founder's day and change anything.",
                    Modifier.padding(vertical = 8.dp)
                )
                if (kind == Table.MY_DAY) Button({ hub.starterDay() }) { Text("Use the starter day") }
                else Button(::choose) { Icon(Icons.Outlined.UploadFile, null, Modifier.size(18.dp)); Text("  Upload timetable") }
            }
        } else if (shown.isEmpty()) item(key = "off") {
            Quiet("Nothing on $dayName. Add a block, or open another day and copy it here.", Modifier.padding(vertical = 24.dp))
        }
        items(shown, key = { it.block.id }) { slot ->
            val b = slot.block
            val live = date == today && slot.contains(now)
            if (b.id < 0) { LearningRow(slot, live, onIdea); return@items }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (live) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                modifier = Modifier.animateItem().fillMaxWidth()
            ) {
                Row(
                    Modifier.clickable { editing = b }.height(IntrinsicSize.Min).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(5.dp).fillMaxHeight().clip(CircleShape).background(b.area.color))
                    Column(Modifier.weight(1f).padding(start = 12.dp).heightIn(min = 44.dp), verticalArrangement = Arrangement.Center) {
                        Text(b.title, style = MaterialTheme.typography.titleMedium)
                        Text("${clock(b.startMin)} to ${clock(b.endMin)}  ·  " + if (kind == Table.SCHOOL && b.note.isNotBlank()) b.note else duration(b.lengthMin), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (b.vibrate) Icon(Icons.Outlined.Vibration, "Vibrates", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    IconButton({ copying = b }) { Icon(Icons.Outlined.ContentCopy, "Copy ${b.title}", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    if (kind == Table.MY_DAY && date == today) {
                        val done = b.id in stats?.doneBlocks.orEmpty()
                        Tick(done, "Done: ${b.title}", b.area.color) { hub.toggleBlock(b.id, today, !done) }
                    }
                }
            }
        }
        item(key = "add") {
            if (kind == Table.SCHOOL && blocks.isNotEmpty()) FilledTonalButton(::choose, Modifier.padding(top = 8.dp)) {
                Icon(Icons.Outlined.UploadFile, null, Modifier.size(18.dp)); Text("  Upload a new timetable")
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton({ editing = template.copy(startMin = slots.lastOrNull()?.block?.endMin?.takeIf { it in 1..1379 } ?: 540).let { it.copy(endMin = it.startMin + 60) } }) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(if (kind == Table.SCHOOL) "  Add period" else "  Add block")
                }
                OutlinedButton({ importing = true }) {
                    Icon(Icons.Outlined.ContentPaste, null, Modifier.size(18.dp)); Text("  Paste timetable")
                }
            }
        }
    }

    editing?.let { b ->
        BlockSheet(
            b, dayBit, dayName, onClose = { editing = null },
            onDelete = { onlyDay ->
                hub.editPlan(kind, "${b.title} deleted" + if (onlyDay) " from $dayName" else "") { DayEdit.remove(it, b.id, if (onlyDay) dayBit else b.days) }
                editing = null
            }
        ) { new, onlyDay ->
            when {
                new == b -> {}
                onlyDay -> hub.editPlan(kind, "Changed on $dayName only", splitFrom = b.id) { DayEdit.changeOn(it, new, dayBit) }
                else -> hub.saveBlock(new)
            }
            editing = null
        }
    }
    copying?.let { b ->
        CopySheet("Copy ${b.title}", b, 0, onClose = { copying = null }) { to, start, _ ->
            hub.editPlan(kind, "${b.title} copied") { DayEdit.copyBlock(it, b, to, start) }
            copying = null
        }
    }
    if (copyingDay) CopySheet("Copy $dayName", null, dayBit, onClose = { copyingDay = false }) { to, _, replace ->
        hub.editPlan(kind, "$dayName copied") { DayEdit.copyDay(it, dayBit, to, replace) }
        copyingDay = false
    }
    upload?.let { TimetableSheet(hub, it, onRetry = { upload = null; choose() }) { upload = null } }
    if (importing) ImportSheet(kind, hasExisting = blocks.isNotEmpty(), onClose = { importing = false }) { parsed, replace ->
        hub.importTable(parsed, if (replace) kind else null); importing = false
    }
}

/** Hours at school, used for thinking and learning. Tapping it opens the notes to write the idea down. */
@Composable
private fun LearningRow(slot: Slot, live: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, if (live) scheme.primary else scheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClickLabel = "Write an idea", onClick = onClick).padding(14.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Lightbulb, null, Modifier.size(20.dp), tint = scheme.onSurfaceVariant)
        Column(Modifier.padding(start = 12.dp)) {
            Text(slot.block.title, style = MaterialTheme.typography.titleSmall)
            Text("${clock(slot.block.startMin)} to ${clock(slot.block.endMin)}  ·  ${duration(slot.block.lengthMin)}", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SwitchRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (sub != null) Quiet(sub)
        }
        Switch(checked, onChange)
    }
}

@Composable
fun TimeButton(label: String, min: Int, modifier: Modifier, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    Panel(modifier, onClick = {
        TimePickerDialog(context, { _, h, m -> onPick(h * 60 + m) }, min / 60 % 24, min % 60, false).show()
    }, color = MaterialTheme.colorScheme.surfaceVariant, padding = 14.dp) {
        Quiet(label)
        Text(clock(min), style = MaterialTheme.typography.titleLarge)
    }
}

/** Picks the days to copy to. A single [block] can also get another time, a whole day can replace what's there. */
@Composable
private fun CopySheet(title: String, block: Block?, from: Int, onClose: () -> Unit, onCopy: (days: Int, start: Int, replace: Boolean) -> Unit) {
    var days by remember { mutableIntStateOf(0) }
    var start by remember { mutableIntStateOf(block?.startMin ?: 0) }
    var replace by remember { mutableStateOf(true) }
    Sheet(title, onClose) {
        Text("Copy to", style = MaterialTheme.typography.titleMedium)
        DayPicker(days) { days = it and from.inv() }
        if (block != null) TimeButton("Starts", start, Modifier.fillMaxWidth()) { start = it }
        else SwitchRow("Replace what's on those days", "Turn off to add to it instead", replace) { replace = it }
        Button({ onCopy(days, start, replace) }, Modifier.fillMaxWidth().height(50.dp), enabled = days != 0) { Text("Copy") }
    }
}

@Composable
private fun BlockSheet(block: Block, day: Int, dayName: String, onClose: () -> Unit, onDelete: (onlyDay: Boolean) -> Unit, onSave: (Block, onlyDay: Boolean) -> Unit) {
    var b by remember { mutableStateOf(block) }
    val repeats = block.id != 0L && block.days != day
    var onlyDay by remember { mutableStateOf(repeats) }
    Sheet(if (block.id == 0L) "New block" else "Edit block", onClose) {
        if (repeats) {
            Pills(listOf(true, false), onlyDay, { if (it) "Only $dayName" else "All ${Integer.bitCount(block.days)} days" }) { onlyDay = it; b = b.copy(days = block.days) }
        }
        Field(b.title, { b = b.copy(title = it) }, "What", placeholder = if (b.kind == Table.SCHOOL) "Physics" else "Startup build session")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TimeButton("Starts", b.startMin, Modifier.weight(1f)) { b = b.copy(startMin = it, endMin = (it + b.lengthMin) % 1440) }
            TimeButton("Ends", b.endMin, Modifier.weight(1f)) { b = b.copy(endMin = it) }
        }
        if (!onlyDay) DayPicker(b.days) { b = b.copy(days = it) }
        AreaPicker(b.area) { b = b.copy(area = it) }
        SwitchRow("Vibrate at the start", null, b.vibrate) { b = b.copy(vibrate = it) }
        Field(b.note, { b = b.copy(note = it) }, "Note (shown when it starts)", lines = 2)
        SaveRow(b.title.isNotBlank() && b.days != 0 && b.startMin != b.endMin, { onDelete(onlyDay) }.takeIf { block.id != 0L }) { onSave(b.copy(title = b.title.trim()), onlyDay) }
    }
}

@Composable
fun AreaPicker(selected: Area, onSelect: (Area) -> Unit) {
    Row(Modifier.horizontalScrollable(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Area.entries.forEach { a -> Pill(a.label, a == selected, dot = a.color) { onSelect(a) } }
    }
}

@Composable
fun SaveRow(enabled: Boolean, onDelete: (() -> Unit)?, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onDelete != null) TextButton(onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        Button(onSave, Modifier.weight(1f).height(50.dp), enabled = enabled) { Text("Save") }
    }
}

@Composable
private fun ImportSheet(kind: Table, hasExisting: Boolean, onClose: () -> Unit, onImport: (List<Block>, Boolean) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }
    val result = remember(text) { TimetableImport.parse(text, kind) }
    Sheet("Paste timetable", onClose) {
        Quiet("One entry per line. Put the day on its own line, or before the time.")
        Field(text, { text = it }, "Timetable", placeholder = "Monday\n9:00-9:45 Maths\n9:45-10:30 Physics\nTue, Thu 2-3pm Computer lab", lines = 7)
        if (text.isNotBlank()) {
            Text("${result.blocks.size} entries found", style = MaterialTheme.typography.titleMedium)
            result.blocks.take(4).forEach { b ->
                val days = DAY_LETTERS.filterIndexed { i, _ -> b.days and (1 shl i) != 0 }.joinToString(" ")
                Quiet("${clock(b.startMin)} to ${clock(b.endMin)}  ${b.title}  ($days)")
            }
            if (result.skipped.isNotEmpty()) Text(
                "Couldn't find a time in: ${result.skipped.take(3).joinToString("; ")}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error
            )
        }
        if (hasExisting) SwitchRow("Replace what's there now", null, replace) { replace = it }
        SaveRow(result.blocks.isNotEmpty(), null) { onImport(result.blocks, replace) }
    }
}
