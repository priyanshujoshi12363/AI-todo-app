package com.example.voicetodo.ui

import androidx.compose.ui.Modifier
import android.app.AlarmManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicetodo.data.Prefs
import com.example.voicetodo.notify.Buzzer

@Composable
fun SettingsSheet(prefs: Prefs, onClose: () -> Unit) {
    val context = LocalContext.current
    val alarms by prefs.alarmsOn.collectAsStateWithLifecycle()
    val school by prefs.schoolOn.collectAsStateWithLifecycle()
    val market by prefs.marketOn.collectAsStateWithLifecycle()
    val times by prefs.marketTimes.collectAsStateWithLifecycle()
    val live by prefs.liveOn.collectAsStateWithLifecycle()
    val buzz by prefs.buzzSeconds.collectAsStateWithLifecycle()
    fun open(action: String, withPackage: Boolean = true) = runCatching {
        context.startActivity(Intent(action).apply { if (withPackage) data = Uri.parse("package:${context.packageName}") })
    }

    Sheet("Settings", { Buzzer.stop(context); onClose() }) {
        SwitchRow("Timetable alarms", "Vibrate when a block starts. Never plays a sound.", alarms, prefs::setAlarms)
        Text("Vibrate for", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(3, 10, 20, 30).forEach { s -> Pill("$s s", s == buzz) { prefs.setBuzz(s); Buzzer.buzz(context, 2) } }
        }
        SwitchRow("School is on", "Turn off in the holidays", school, prefs::setSchool)
        SwitchRow("Market analysis reminders", "Every day, with gold and Bitcoin prices", market, prefs::setMarket)
        if (market) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            times.forEachIndexed { i, t ->
                TimeButton(if (i == 0) "First" else "Second", t, Modifier.weight(1f)) { v -> prefs.setMarketTimes(times.mapIndexed { j, x -> if (j == i) v else x }) }
            }
        }
        SwitchRow("Live plan in notifications", "Now, next, tasks and milestones", live, prefs::setLive)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            Quiet("Notifications are blocked, so the live plan can't show.")
            OutlinedButton({
                runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
            }) { Text("Allow notifications") }
        }
        if (Build.VERSION.SDK_INT >= 31 && !context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()) {
            Quiet("Exact alarms are off, so blocks may buzz late.")
            OutlinedButton({ open(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) }) { Text("Allow exact alarms") }
        }
        Quiet("If alarms stop when the app is closed, set the battery mode to Unrestricted. Xiaomi, Realme, Oppo and Vivo phones also need Autostart turned on.")
        OutlinedButton({ open(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }) { Text("Open app settings") }
    }
}
