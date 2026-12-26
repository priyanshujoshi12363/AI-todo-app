package com.example.voicetodo.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.voicetodo.practice.AiFact
import com.example.voicetodo.practice.AiFacts
import com.example.voicetodo.practice.FactTopic
import java.time.LocalDate

private const val AI_NEWS = "AI chips OR GPU OR semiconductor OR \"AI data center\""

/** How AI and its hardware work, one remarkable fact at a time, plus today's headlines about it. */
@Composable
fun FactsScreen(vm: FeedsViewModel, onWatch: (String) -> Unit) {
    val context = LocalContext.current
    var picked by rememberSaveable { mutableStateOf<FactTopic?>(null) }
    val daily = remember { AiFacts.ALL[(LocalDate.now().toEpochDay() * 7 % AiFacts.ALL.size).toInt()] }
    LaunchedEffect(Unit) { vm.loadNews(AI_NEWS) }
    val news = vm.news[AI_NEWS]?.data?.stories.orEmpty()

    Column(Modifier.fillMaxSize()) {
        Pills(listOf(null) + FactTopic.entries, picked, { it?.label ?: "All" }, Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { picked = it }
        LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (picked == null) {
                item(key = "daily") { FactCard(daily, "Today's fact", true, onWatch) }
                if (news.isNotEmpty()) {
                    item(key = "news") { SectionTitle("AI hardware now", Modifier.padding(top = 8.dp)) }
                    items(news.take(4), key = { it.link }) { s -> StoryRow(s) { openLink(context, s.link) } }
                }
                item(key = "more") { SectionTitle("More facts", Modifier.padding(top = 8.dp)) }
            }
            items(AiFacts.ALL.filter { if (picked == null) it != daily else it.topic == picked }, key = { it.big + it.topic }) { FactCard(it, it.topic.label, false, onWatch) }
        }
    }
}

@Composable
private fun FactCard(f: AiFact, label: String, large: Boolean, onWatch: (String) -> Unit) {
    val context = LocalContext.current
    Panel(color = if (large) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface) {
        Quiet(label)
        Text(f.big, Modifier.padding(top = 2.dp, bottom = 6.dp), style = if (large) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
        Text(f.text, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalButton({ onWatch(f.search) }) { Text("Watch") }
            TextButton({ openLink(context, f.link) }) { Text(f.source, maxLines = 1) }
        }
    }
}
