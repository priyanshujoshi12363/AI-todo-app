package com.example.voicetodo.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private var overlay by mutableStateOf<(@Composable () -> Unit)?>(null)

/** Placed once at the app's root, above the tabs. */
@Composable
fun FullScreenHost() {
    overlay?.let { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { it() } }
}

/** Shows [content] over the whole app in landscape with the system bars hidden, for as long as this is composed. */
@Composable
fun FullScreen(onClose: () -> Unit, content: @Composable () -> Unit) {
    val current by rememberUpdatedState(content)
    val activity = LocalContext.current as? Activity
    DisposableEffect(Unit) {
        val shown: @Composable () -> Unit = { current() }
        overlay = shown
        val bars = activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            if (overlay === shown) overlay = null
            bars?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    BackHandler(onBack = onClose)
}
