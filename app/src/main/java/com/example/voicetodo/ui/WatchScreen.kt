package com.example.voicetodo.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.graphics.Color as AndroidColor
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.voicetodo.data.FUN
import com.example.voicetodo.net.YouTube
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TOPIC_ORDER = listOf("Founders", "AI", "Maths", "Chess", "Guitar")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchScreen(vm: FeedsViewModel, practice: PracticeViewModel, onPractice: () -> Unit) {
    val channels by vm.channels.collectAsStateWithLifecycle()
    val breakUntil by vm.prefs.breakUntil.collectAsStateWithLifecycle()
    val solved by practice.solvedToday.collectAsStateWithLifecycle()
    val list = channels ?: return
    val topics = list.map { it.topic }.distinct().sortedBy { TOPIC_ORDER.indexOf(it).let { i -> if (it == FUN) 100 else if (i < 0) 50 else i } }
    val topic = topics.find { it == vm.watchTopic } ?: topics.firstOrNull() ?: FUN
    var playing by remember { mutableStateOf<YouTube.Video?>(null) }
    var editing by remember { mutableStateOf(false) }
    val mine = list.filter { it.topic == topic }

    var onBreak by remember { mutableStateOf(breakUntil > System.currentTimeMillis()) }
    LaunchedEffect(breakUntil) {
        val left = breakUntil - System.currentTimeMillis()
        onBreak = left > 0
        if (left > 0) { delay(left); onBreak = false }
    }
    LaunchedEffect(topic, mine.map { it.channelId }, onBreak) { if (topic != FUN || onBreak) vm.loadVideos(topic, mine) }

    Column(Modifier.fillMaxSize()) {
        playing?.let { v ->
            key(v.id) { Player(v, onRelated = { vm.search(v.title) }) { playing = null } }
        }
        val focus = LocalFocusManager.current
        OutlinedTextField(
            vm.searchText, { vm.searchText = it }, Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp), singleLine = true,
            placeholder = { Text("Search videos") }, shape = RoundedCornerShape(24.dp), leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { if (vm.searchText.isNotEmpty() || vm.searched.isNotEmpty()) IconButton({ vm.search(""); focus.clearFocus() }) { Icon(Icons.Rounded.Close, "Clear search") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { vm.search(vm.searchText); focus.clearFocus() }
        )
        if (vm.searched.isNotEmpty()) {
            BackHandler(playing == null) { vm.search("") }
            VideoList(vm.found, "No videos found. Try other words.", { vm.search(vm.searched) }) { playing = it }
            return@Column
        }
        Row(Modifier.padding(start = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Pills(topics, topic, { it }, Modifier.weight(1f)) { vm.watchTopic = it }
            TextButton({ editing = true }) { Text("Edit") }
        }
        if (topic == FUN && !onBreak) { BreakGate(solved, onPractice) { vm.startBreak(it) }; return@Column }
        if (topic == FUN) BreakBar(breakUntil) { vm.endBreak() }

        val state = vm.videos[topic] ?: Load()
        PullToRefreshBox(state.busy && state.data != null, { vm.loadVideos(topic, mine, force = true) }) {
            VideoList(state, "No videos here yet. Add a channel with Edit.", { vm.loadVideos(topic, mine, force = true) }) { playing = it }
        }
    }

    if (editing) {
        val scope = rememberCoroutineScope()
        var link by remember { mutableStateOf("") }
        var name by remember { mutableStateOf(topic) }
        var error by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        Sheet("Channels", { editing = false }) {
            mine.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    TextButton({ vm.removeChannel(c) }) { Text("Remove") }
                }
            }
            Field(link, { link = it; error = null }, "Channel link or @handle", placeholder = "youtube.com/@channel")
            Field(name, { name = it }, "Topic")
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            SaveRow(link.isNotBlank() && name.isNotBlank() && !busy, null) {
                busy = true
                scope.launch { error = vm.addChannel(link, name.trim()); busy = false; if (error == null) { vm.watchTopic = name.trim(); editing = false } }
            }
        }
    }
}

@Composable
private fun VideoList(state: Load<List<YouTube.Video>>, empty: String, onRetry: () -> Unit, onPlay: (YouTube.Video) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        val videos = state.data
        when {
            videos == null && state.failed -> item { LoadError("Can't load videos. Check your connection.", onRetry) }
            videos == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            videos.isEmpty() -> item { Quiet(empty) }
            else -> items(videos, key = { it.id }) { v ->
                Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable { onPlay(v) }) {
                    AsyncImage(
                        v.thumb, null, Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentScale = ContentScale.Crop
                    )
                    Text(v.title, Modifier.padding(4.dp, 10.dp, 4.dp, 2.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Quiet(if (v.at > 0) "${v.channel}  ·  ${ago(v.at)}" else v.channel, Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun BreakGate(solved: Int, onPractice: () -> Unit, onStart: (Int) -> Unit) {
    var minutes by rememberSaveable { mutableStateOf(15) }
    Panel(Modifier.padding(16.dp), padding = 20.dp) {
        Text(if (solved > 0) "You earned this" else "Need a rest?", style = MaterialTheme.typography.headlineMedium)
        Quiet(
            if (solved > 0) "$solved solved today. Pick how long, and your phone will vibrate when it's over."
            else "Solve one problem first and enjoy it more, or start a timed break now. Your phone will vibrate when it's over.",
            Modifier.padding(vertical = 10.dp)
        )
        Pills(listOf(10, 15, 20, 30), minutes, { "$it min" }) { minutes = it }
        Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ onStart(minutes) }) { Text("Start break") }
            if (solved == 0) TextButton(onPractice) { Text("Solve one first") }
        }
    }
}

@Composable
private fun BreakBar(until: Long, onEnd: () -> Unit) {
    val now by rememberNow()
    val left = remember(now, until) { ((until - System.currentTimeMillis()) / 1000).coerceAtLeast(0) }
    Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Break ends in %d:%02d".format(left / 60, left % 60), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
        TextButton(onEnd) { Text("End break") }
    }
}

/** YouTube's own embedded player, with full-screen support. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun Player(video: YouTube.Video, onRelated: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? Activity
    var fullscreen by remember { mutableStateOf<Pair<View, WebChromeClient.CustomViewCallback>?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }

    fun leaveFullscreen() {
        val (view, callback) = fullscreen ?: return
        fullscreen = null
        (view.parent as? ViewGroup)?.removeView(view)
        callback.onCustomViewHidden()
        activity?.apply {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
    }
    BackHandler { if (fullscreen != null) leaveFullscreen() else onClose() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { web?.onPause() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { web?.onResume() }

    Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
        AndroidView(
            modifier = Modifier.fillMaxWidth().aspectRatio(16 / 9f),
            factory = { ctx ->
                if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) WebView.setWebContentsDebuggingEnabled(true)
                WebView(ctx).apply {
                    // Without this the page is laid out with zero height: sound but no picture.
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setBackgroundColor(AndroidColor.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = object : WebViewClient() {
                        // Links inside the player (title, end cards) open outside, never in this small frame.
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            if (!request.isForMainFrame) return false
                            openLink(ctx, request.url.toString()); return true
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                            fullscreen = view to callback
                            activity?.apply {
                                view.setBackgroundColor(AndroidColor.BLACK)
                                (window.decorView as ViewGroup).addView(view, FrameLayout.LayoutParams(-1, -1))
                                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                WindowCompat.getInsetsController(window, window.decorView).hide(WindowInsetsCompat.Type.systemBars())
                            }
                        }
                        override fun onHideCustomView() = leaveFullscreen()
                    }
                    // YouTube requires embedded players to identify the app through the page origin.
                    val origin = "https://${ctx.packageName}"
                    loadDataWithBaseURL(
                        origin,
                        """<html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
                        <style>html,body,iframe{margin:0;border:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body>
                        <iframe src="https://www.youtube.com/embed/${video.id}?autoplay=1&playsinline=1&rel=0&origin=$origin" allow="autoplay; encrypted-media; fullscreen" allowfullscreen></iframe></body></html>""",
                        "text/html", "utf-8", null
                    )
                    web = this
                }
            },
            onRelease = { leaveFullscreen(); it.stopLoading(); it.destroy(); web = null }
        )
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(video.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            TextButton(onRelated) { Text("Related") }
            TextButton({ openLink(context, "https://www.youtube.com/watch?v=${video.id}") }) { Text("YouTube") }
            IconButton(onClose) { Icon(Icons.Rounded.Close, "Close video") }
        }
    }
}
