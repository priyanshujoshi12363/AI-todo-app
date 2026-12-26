package com.example.voicetodo.ui

import androidx.compose.foundation.layout.height
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

enum class Explore(val label: String) { PRACTICE("Practice"), MARKETS("Markets"), NEWS("News"), FACTS("AI facts"), WATCH("Watch") }

@Composable
fun ExploreScreen(section: Explore, onSection: (Explore) -> Unit, modifier: Modifier = Modifier) {
    val practice: PracticeViewModel = viewModel()
    val feeds: FeedsViewModel = viewModel()
    Column(modifier.fillMaxSize()) {
        TabRow(section.ordinal, Modifier.padding(bottom = 12.dp), containerColor = MaterialTheme.colorScheme.background) {
            Explore.entries.forEach { e ->
                Tab(section == e, { onSection(e) }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.height(48.dp)) {
                    Text(e.label, maxLines = 1, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        AnimatedContent(section, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "explore") {
            when (it) {
                Explore.PRACTICE -> PracticeScreen(practice)
                Explore.MARKETS -> MarketsScreen(feeds)
                Explore.NEWS -> NewsScreen(feeds)
                Explore.FACTS -> FactsScreen(feeds) { q -> feeds.search(q); onSection(Explore.WATCH) }
                Explore.WATCH -> WatchScreen(feeds, practice) { onSection(Explore.PRACTICE) }
            }
        }
    }
}
