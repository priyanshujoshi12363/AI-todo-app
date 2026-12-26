package com.example.voicetodo.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.voicetodo.data.ActionType
import com.example.voicetodo.data.Recurrence
import com.example.voicetodo.data.Todo
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

private fun local(ms: Long): LocalDateTime = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime()

fun formatDue(ms: Long): String {
    val t = local(ms)
    val time = t.format(timeFmt).lowercase()
    return when (t.toLocalDate()) {
        LocalDate.now() -> time
        LocalDate.now().plusDays(1) -> "Tomorrow, $time"
        LocalDate.now().minusDays(1) -> "Yesterday, $time"
        else -> "${t.format(dayFmt)}, $time"
    }
}

@Composable
fun DueText(ms: Long, open: Boolean = true) = Text(
    formatDue(ms), style = MaterialTheme.typography.labelMedium,
    color = if (open && ms < System.currentTimeMillis()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
)

@Composable
fun TodoListScreen(
    todos: List<Todo>, onToggle: (Todo) -> Unit, onDelete: (Todo) -> Unit, onSave: (Todo) -> Unit,
    onAddTyped: (String) -> Unit, modifier: Modifier = Modifier
) {
    var editing by rememberEditing<Todo>()
    var input by rememberSaveable { mutableStateOf("") }
    fun submit() { if (input.isNotBlank()) { onAddTyped(input); input = "" } }

    val today = LocalDate.now()
    val open = todos.filter { !it.isDone }
    val groups = listOf(
        "Today" to open.filter { it.dueAt != null && !local(it.dueAt).toLocalDate().isAfter(today) },
        "Coming up" to open.filter { it.dueAt != null && local(it.dueAt).toLocalDate().isAfter(today) },
        "Any time" to open.filter { it.dueAt == null },
        "Done" to todos.filter { it.isDone }.sortedByDescending { it.doneAt ?: 0 }.take(30)
    )

    Column(modifier) {
        OutlinedTextField(
            input, { input = it }, Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp),
            placeholder = { Text("Finish deck and call papa at 6 pm") }, singleLine = true, shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { submit() },
            trailingIcon = { IconButton(::submit, enabled = input.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Add task") } }
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (todos.isEmpty()) item {
                Panel(padding = 20.dp) {
                    Text("Say it, it's saved", style = MaterialTheme.typography.headlineSmall)
                    Quiet("“And” starts a new task, and one day covers them all:", Modifier.padding(top = 8.dp))
                    listOf(
                        "Tomorrow I have to finish the deck and practise guitar",
                        "Call mom at 6 pm and open YouTube at 9 pm",
                        "Kal shaam 6 baje papa ko call karo", "Daily standup at 9 am"
                    ).forEach { Text("“$it”", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge) }
                }
            }
            groups.filter { it.second.isNotEmpty() }.forEach { (name, list) ->
                item(key = name) { SectionTitle(name) { Quiet("${list.size}") } }
                items(list, key = { it.id }) { TaskRow(it, onToggle, Modifier.animateItem()) { editing = it } }
            }
        }
    }
    editing?.let { t ->
        TaskSheet(t, onClose = { editing = null }, onDelete = { onDelete(t); editing = null }) { onSave(it); editing = null }
    }
}

@Composable
private fun TaskRow(t: Todo, onToggle: (Todo) -> Unit, modifier: Modifier, onEdit: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(16.dp), color = scheme.surface, modifier = modifier.fillMaxWidth()) {
        Row(Modifier.clickable(onClick = onEdit).padding(6.dp, 6.dp, 14.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tick(t.isDone, if (t.isDone) "Reopen ${t.title}" else "Complete ${t.title}") { onToggle(t) }
            Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    t.title, style = MaterialTheme.typography.titleMedium,
                    color = if (t.isDone) scheme.onSurfaceVariant else scheme.onSurface,
                    textDecoration = if (t.isDone) TextDecoration.LineThrough else null
                )
                if (t.dueAt != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    DueText(t.dueAt, !t.isDone)
                    if (t.recurrence != Recurrence.NONE) {
                        Icon(Icons.Outlined.Repeat, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant)
                        Text(t.recurrence.label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
            actionIcon(t.actionType)?.let { (icon, label) -> Icon(icon, label, Modifier.size(20.dp), tint = scheme.onSurfaceVariant) }
        }
    }
}

private val Recurrence.label get() = when (this) { Recurrence.NONE -> "Once"; Recurrence.DAILY -> "Daily"; Recurrence.WEEKLY -> "Weekly" }

private fun actionIcon(a: ActionType): Pair<ImageVector, String>? = when (a) {
    ActionType.CALL -> Icons.Outlined.Call to "Calls when due"
    ActionType.SMS -> Icons.Outlined.Sms to "Texts when due"
    ActionType.WHATSAPP -> Icons.Outlined.ChatBubbleOutline to "Opens WhatsApp when due"
    ActionType.OPEN_APP -> Icons.Outlined.OpenInNew to "Opens the app when due"
    ActionType.NAVIGATE -> Icons.Outlined.Navigation to "Starts navigation when due"
    ActionType.NONE -> null
}

@Composable
private fun TaskSheet(todo: Todo, onClose: () -> Unit, onDelete: () -> Unit, onSave: (Todo) -> Unit) {
    val context = LocalContext.current
    var title by remember { mutableStateOf(todo.title) }
    var contact by remember { mutableStateOf(todo.contactName.orEmpty()) }
    var due by remember { mutableStateOf(todo.dueAt?.let(::local)) }
    var repeat by remember { mutableStateOf(todo.recurrence) }
    fun pickTime(d: LocalDate) {
        val t = due ?: LocalDateTime.now().plusHours(1).withMinute(0)
        TimePickerDialog(context, { _, h, m -> due = d.atTime(h, m) }, t.hour, t.minute, false).show()
    }
    fun pickDate() {
        val d = due?.toLocalDate() ?: LocalDate.now()
        DatePickerDialog(context, { _, y, m, day -> pickTime(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
    }
    Sheet("Edit task", onClose) {
        Field(title, { title = it }, "Task")
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(::pickDate) {
                Text(due?.let { "${it.format(dayFmt)}, ${it.format(timeFmt).lowercase()}" } ?: "Set a reminder")
            }
            if (due != null) TextButton({ due = null; repeat = Recurrence.NONE }) { Text("Remove") }
        }
        if (due != null) Pills(Recurrence.entries, repeat, { it.label }) { repeat = it }
        if (todo.contactName != null) Field(contact, { contact = it }, "Contact")
        SaveRow(title.isNotBlank(), onDelete) {
            onSave(todo.copy(
                title = title.trim(), recurrence = repeat,
                dueAt = due?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
                contactName = contact.trim().ifBlank { null },
                phoneNumber = if (contact.trim() == todo.contactName.orEmpty()) todo.phoneNumber else null
            ))
        }
    }
}
