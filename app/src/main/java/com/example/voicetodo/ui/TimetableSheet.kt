package com.example.voicetodo.ui

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.voicetodo.data.Block
import com.example.voicetodo.schedule.TimetableGrid

private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/** Reads the chosen file and sets the school timetable straight away. Only asks when the class is split into batches. */
@Composable
fun TimetableSheet(hub: HubViewModel, uri: Uri, onRetry: () -> Unit, onClose: () -> Unit) {
    var result by remember(uri) { mutableStateOf<TimetableGrid.Result?>(null) }
    var error by remember(uri) { mutableStateOf<String?>(null) }
    var before by remember(uri) { mutableStateOf<List<Block>?>(null) }
    var batch by remember(uri) { mutableStateOf<String?>(null) }
    var saved by remember(uri) { mutableStateOf<List<Block>>(emptyList()) }

    suspend fun apply(r: TimetableGrid.Result, b: String?) {
        val blocks = r.blocks(b)
        val old = hub.replaceSchool(blocks)
        if (before == null) before = old
        batch = b; saved = blocks
    }
    var pick by remember(uri) { mutableStateOf<String?>(null) }
    LaunchedEffect(uri) {
        hub.readTimetable(uri).onSuccess { r -> result = r; if (r.batches.isEmpty()) apply(r, null) }
            .onFailure { error = (it as? TimetableGrid.Unreadable)?.message ?: "Couldn't read that file. Try the original PDF or a sharper photo." }
    }
    LaunchedEffect(pick) { val r = result; val b = pick; if (r != null && b != null && b != batch) apply(r, b) }

    Sheet(if (saved.isEmpty()) "School timetable" else "Your timetable is set", onClose) {
        val r = result
        when {
            error != null -> {
                Text(error!!, color = MaterialTheme.colorScheme.error)
                Button(onRetry) { Text("Choose another file") }
            }
            r == null -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp); Quiet("  Reading it on your phone") }
            else -> {
                if (r.label.isNotBlank()) Quiet(r.label)
                if (r.batches.isNotEmpty()) {
                    Text("Which lab batch are you in?", style = MaterialTheme.typography.titleMedium)
                    Pills(r.batches, batch, { "Batch $it" }) { pick = it }
                }
                if (saved.isNotEmpty()) {
                    Text("Your phone will vibrate at the start of each class. My day shows your time at school as thinking and learning.", style = MaterialTheme.typography.bodyLarge)
                    DAY_NAMES.forEachIndexed { d, name ->
                        val day = saved.filter { it.days and (1 shl d) != 0 }.sortedBy { it.startMin }
                        if (day.isNotEmpty()) Column {
                            Text(name, Modifier.padding(top = 4.dp, bottom = 2.dp), style = MaterialTheme.typography.titleMedium)
                            day.forEach { b -> Quiet("${clock(b.startMin)} to ${clock(b.endMin)}  ${b.title}") }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ before?.let(hub::restoreSchool); onClose() }) { Text("Undo") }
                        Button(onClose, Modifier.weight(1f).height(50.dp)) { Text("Done") }
                    }
                }
            }
        }
    }
}
