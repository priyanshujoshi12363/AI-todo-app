package com.example.voicetodo.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.voicetodo.nlp.AiModel
import com.example.voicetodo.nlp.LocalAi

private val STARTERS = listOf("What should I do now?", "How am I doing?", "How are my goals going?", "What's tomorrow?")

@Composable
fun ChatScreen(vm: ChatViewModel, onDictate: ((String) -> Unit) -> Unit, modifier: Modifier = Modifier) {
    var input by rememberSaveable { mutableStateOf("") }
    var managing by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { vm.open() }
    LaunchedEffect(vm.messages.size, vm.messages.lastOrNull()?.text?.length) { if (vm.messages.isNotEmpty()) list.scrollToItem(vm.messages.lastIndex, Int.MAX_VALUE / 2) }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(16.dp, 8.dp, 4.dp, 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ask", style = MaterialTheme.typography.headlineSmall)
                val d = vm.download
                Quiet(
                    when {
                        d is LocalAi.Download.Running -> if (d.waiting) "Waiting to download" else "Downloading AI, ${d.percent}%"
                        vm.state == AiState.READY -> "${vm.model?.label} model, offline"
                        vm.state == AiState.LOADING -> "Loading the model"
                        vm.state == AiState.FAILED -> "The model couldn't start on this phone"
                        else -> "Knows your plan and goals"
                    }
                )
            }
            if (vm.messages.isNotEmpty()) IconButton(vm::clear, enabled = !vm.thinking) { Icon(Icons.Outlined.DeleteSweep, "Clear chat") }
            IconButton({ managing = true }) { Icon(Icons.Outlined.Memory, "AI model") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (vm.messages.isEmpty()) {
                if (vm.state == AiState.NONE) item { ModelCard(vm) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        STARTERS.forEach { q -> OutlinedButton({ vm.send(q) }, Modifier.heightIn(min = 48.dp)) { Text(q) } }
                        Quiet("Or say “remind me to call papa at 6 pm and finish the deck”.", Modifier.padding(top = 6.dp))
                    }
                }
            }
            itemsIndexed(vm.messages) { _, m -> Bubble(m) { managing = true } }
        }
        OutlinedTextField(
            input, { input = it }, Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 12.dp),
            placeholder = { Text("Ask anything") }, maxLines = 5, shape = RoundedCornerShape(24.dp),
            leadingIcon = { IconButton({ onDictate { input = (input + " " + it).trim() } }) { Icon(Icons.Rounded.Mic, "Dictate") } },
            trailingIcon = {
                if (vm.thinking) IconButton(vm::stop) { Icon(Icons.Rounded.Stop, "Stop answering") }
                else IconButton({ vm.send(input); input = "" }, enabled = input.isNotBlank()) { Icon(Icons.AutoMirrored.Rounded.Send, "Send") }
            }
        )
    }
    if (managing) Sheet("Offline AI", { managing = false }) {
        ModelCard(vm)
        if (vm.model != null) TextButton({ vm.removeModel(); managing = false }, enabled = !vm.thinking) { Text("Remove the model", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Bubble(m: ChatMsg, onGetModel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth(), contentAlignment = if (m.user) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            Modifier.widthIn(max = 330.dp), color = if (m.user) scheme.primary else scheme.surface,
            shape = if (m.user) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
        ) {
            Column(Modifier.padding(16.dp, 11.dp)) {
                if (m.text.isEmpty()) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else SelectionContainer { Text(m.text, color = if (m.user) scheme.onPrimary else scheme.onSurface, style = MaterialTheme.typography.bodyLarge) }
                if (m.needsModel) Button(onGetModel, Modifier.padding(top = 10.dp)) { Text("Get the offline AI") }
            }
        }
    }
}

@Composable
private fun ModelCard(vm: ChatViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::importModel) }
    Panel(color = MaterialTheme.colorScheme.surfaceVariant) {
        Text("Your own AI, on this phone", style = MaterialTheme.typography.titleLarge)
        Quiet("One download, then it works without internet and your goals never leave the phone.", Modifier.padding(vertical = 8.dp))
        val d = vm.download
        when {
            vm.importing != null -> { Quiet("Importing, ${vm.importing}%"); Meter(vm.importing!! / 100f, MaterialTheme.colorScheme.primary, Modifier.padding(top = 8.dp)) }
            d is LocalAi.Download.Running -> {
                Text("${d.model.label}: ${d.percent}%", style = MaterialTheme.typography.titleMedium)
                Meter(d.percent / 100f, MaterialTheme.colorScheme.primary, Modifier.padding(vertical = 8.dp))
                Quiet("You can leave the app. It continues in the background.")
                TextButton(vm::cancelDownload) { Text("Cancel") }
            }
            else -> {
                listOf(AiModel.SMART to "Better answers. For phones with 6 GB RAM or more.", AiModel.FAST to "Quicker and lighter, simpler answers.").forEach { (m, text) ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("${m.label}, ${if (m.size > 1_000_000_000) "%.1f GB".format(m.size / 1e9) else "${m.size / 1_000_000} MB"}", style = MaterialTheme.typography.titleMedium)
                            Quiet(text)
                        }
                        if (vm.model == m) Quiet("In use") else Button({ vm.getModel(m) }, enabled = !vm.thinking) { Text("Download") }
                    }
                }
                TextButton({ picker.launch(arrayOf("*/*")) }, enabled = !vm.thinking) { Text("I already have a .task file") }
            }
        }
        vm.error?.let { Text(it, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    }
}
