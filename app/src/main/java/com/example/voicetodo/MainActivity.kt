package com.example.voicetodo

import com.example.voicetodo.notify.Buzzer
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.voicetodo.data.ActionType
import com.example.voicetodo.data.Todo
import com.example.voicetodo.notify.LiveHub
import com.example.voicetodo.stt.AndroidSpeech
import com.example.voicetodo.ui.*
import com.example.voicetodo.ui.theme.VoiceTodoTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var speech: AndroidSpeech
    /** Counts "Speak" taps from the notification so each one starts the mic once. */
    private var voiceRequests by mutableIntStateOf(0)
    private var marketRequests by mutableIntStateOf(0)

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        lifecycleScope.launch(Dispatchers.Default) { LiveHub.refresh(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        speech = AndroidSpeech(applicationContext)
        // Contacts, calls and SMS are asked for only when a task needs them.
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) takeVoice(intent)
        setContent { VoiceTodoTheme { AppRoot(speech, voiceRequests, marketRequests) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeVoice(intent)
    }

    private fun takeVoice(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_VOICE, false) == true) voiceRequests++
        if (intent?.getBooleanExtra(EXTRA_MARKETS, false) == true) { marketRequests++; Buzzer.stop(this) }
    }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    override fun onDestroy() {
        speech.release()
        super.onDestroy()
    }

    companion object { const val EXTRA_VOICE = "voice"; const val EXTRA_MARKETS = "markets" }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Outlined.WbSunny),
    PLAN("Plan", Icons.Outlined.ViewTimeline),
    GOALS("Goals", Icons.Outlined.Flag),
    EXPLORE("Explore", Icons.Outlined.Explore),
    AI("Ask", Icons.Outlined.AutoAwesome)
}

@Composable
private fun AppRoot(speech: AndroidSpeech, voiceRequests: Int, marketRequests: Int) {
    val context = LocalContext.current
    val vm: TodoViewModel = viewModel()
    val hub: HubViewModel = viewModel()
    val notesVm: NotesViewModel = viewModel()
    val chatVm: ChatViewModel = viewModel()
    val feeds: FeedsViewModel = viewModel()
    val todos by vm.todos.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var planSection by rememberSaveable { mutableIntStateOf(0) }
    var explore by rememberSaveable { mutableStateOf(Explore.PRACTICE) }
    var notesOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val screens = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val voice = remember { VoiceController() }
    var pendingHandler by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var needsContacts by remember { mutableStateOf<List<Todo>>(emptyList()) }

    fun say(text: String) { scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(text) } }

    LaunchedEffect(Unit) {
        voice.startImpl = { speech.startListening() }
        voice.stopImpl = { speech.stopListening() }
        speech.init(object : AndroidSpeech.Callbacks {
            override fun onReady() { voice.onReady() }
            override fun onPartial(text: String) { voice.onPartial(text) }
            override fun onFinalText(text: String) { voice.onFinal(text) }
            override fun onError(message: String) { voice.onListening(false); say(message) }
            override fun onListeningChanged(listening: Boolean) { voice.onListening(listening) }
        })
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val handler = pendingHandler
        pendingHandler = null
        if (ok && handler != null) voice.request(handler) else if (!ok) say("Allow the microphone to speak tasks")
    }

    fun startVoice(onResult: (String) -> Unit) {
        when {
            !voice.ready -> say("Speech recognition isn't available. Install or enable the Google app.")
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> voice.request(onResult)
            else -> { pendingHandler = onResult; micPermission.launch(Manifest.permission.RECORD_AUDIO) }
        }
    }

    // "Call papa at 6" needs contacts and call access; ask right after such a task is made, then look the number up again.
    val actionPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        needsContacts.forEach(vm::update)
        needsContacts = emptyList()
    }

    fun addTasks(text: String) = vm.addFromSpeech(text) { saved ->
        val wanted = buildSet {
            saved.forEach {
                if (it.actionType in setOf(ActionType.CALL, ActionType.SMS, ActionType.WHATSAPP)) add(Manifest.permission.READ_CONTACTS)
                if (it.actionType == ActionType.CALL) add(Manifest.permission.CALL_PHONE)
                if (it.actionType == ActionType.SMS) add(Manifest.permission.SEND_SMS)
            }
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) {
            needsContacts = saved.filter { it.contactName != null }
            actionPermissions.launch(wanted.toTypedArray())
        }
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val message = if (saved.size == 1) "Added “${saved[0].title}”"
            else "Added ${saved.size} tasks: ${saved.joinToString(", ") { it.title }}"
            if (snackbar.showSnackbar(message, "Undo", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) saved.forEach(vm::delete)
        }
    }

    var handledVoice by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(voiceRequests, voice.ready) {
        if (voiceRequests > handledVoice && voice.ready) { handledVoice = voiceRequests; startVoice(::addTasks) }
    }

    var handledMarkets by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(marketRequests) {
        if (marketRequests > handledMarkets) { handledMarkets = marketRequests; notesOpen = false; explore = Explore.MARKETS; tab = Tab.EXPLORE }
    }

    BackHandler(tab != Tab.TODAY) { tab = Tab.TODAY }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                AnimatedVisibility(tab == Tab.TODAY || tab == Tab.PLAN, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                    FloatingActionButton(
                        { startVoice(::addTasks) }, Modifier.size(64.dp), shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary
                    ) { Icon(Icons.Rounded.Mic, "Speak a task", Modifier.size(28.dp)) }
                }
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { Icon(t.icon, null) }, label = { Text(t.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        ) { padding ->
            AnimatedContent(
                tab, Modifier.padding(padding).consumeWindowInsets(padding).imePadding(),
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (fadeIn(tween(200)) + slideInHorizontally(tween(260)) { dir * it / 12 }) togetherWith fadeOut(tween(90))
                }, label = "tab"
            ) { t ->
                screens.SaveableStateProvider(t.name) {
                    when (t) {
                        Tab.TODAY -> TodayScreen(
                            hub, onToggleTask = vm::toggleDone,
                            onOpenPlan = { planSection = it; tab = Tab.PLAN },
                            onOpenGoals = { tab = Tab.GOALS }, onPractice = { explore = Explore.PRACTICE; tab = Tab.EXPLORE }, onRest = { feeds.watchTopic = com.example.voicetodo.data.FUN; explore = Explore.WATCH; tab = Tab.EXPLORE },
                            onNotes = { notesOpen = true }, onSettings = { settingsOpen = true }
                        )
                        Tab.PLAN -> PlanScreen(hub, planSection, { planSection = it }, tasks = { mod ->
                            TodoListScreen(todos, vm::toggleDone, vm::delete, vm::update, ::addTasks, mod)
                        }, onIdea = { notesOpen = true })
                        Tab.GOALS -> GoalsScreen(hub)
                        Tab.EXPLORE -> ExploreScreen(explore, { explore = it })
                        Tab.AI -> ChatScreen(chatVm, onDictate = ::startVoice)
                    }
                }
            }
        }

        FullScreenHost()
        AnimatedVisibility(notesOpen, enter = fadeIn() + slideInHorizontally { it / 8 }, exit = fadeOut()) {
            BackHandler { notesOpen = false }
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ notesOpen = false }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Today") }
                    Text("Notes", style = MaterialTheme.typography.titleLarge)
                }
                NotesScreen(notesVm, onDictate = { startVoice(it) })
            }
            }
        }

        AnimatedVisibility(voice.listening, enter = fadeIn(), exit = fadeOut()) { ListeningOverlay(voice.partial, voice::stop) }
    }
    if (settingsOpen) SettingsSheet(hub.prefs) { settingsOpen = false }
}

@Composable
private fun ListeningOverlay(partial: String, onStop: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val scale by rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 1.35f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "scale"
    )
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onStop),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), color = scheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.navigationBarsPadding().padding(24.dp, 32.dp, 24.dp, 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text(
                    partial.ifBlank { "Say your tasks" }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                    color = if (partial.isBlank()) scheme.onSurfaceVariant else scheme.onSurface
                )
                Quiet("“And” starts a new task", align = TextAlign.Center)
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(120.dp)) {
                    Box(Modifier.size(80.dp).scale(scale).clip(CircleShape).background(scheme.primary.copy(alpha = 0.25f)))
                    FilledIconButton(onStop, Modifier.size(80.dp)) { Icon(Icons.Rounded.Mic, "Finish speaking", Modifier.size(34.dp)) }
                }
            }
        }
    }
}
