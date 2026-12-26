package com.example.voicetodo.notify

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Silent alarm: vibration only. Uses the alarm channel so it still works from the background and in silent mode. */
object Buzzer {
    // One instance: a vibration can only be cancelled through the object that started it.
    @Volatile private var vibrator: Vibrator? = null

    private fun get(context: Context): Vibrator = vibrator ?: synchronized(this) {
        vibrator ?: (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            context.applicationContext.getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") (context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator))
            .also { vibrator = it }
    }

    fun buzz(context: Context, seconds: Int) {
        // buzz-buzz-pause, repeated for the chosen time.
        val beat = longArrayOf(400, 150, 400, 650)
        val rounds = (seconds * 1000L / beat.sum()).toInt().coerceAtLeast(1)
        val timings = longArrayOf(0) + LongArray(rounds * beat.size) { beat[it % beat.size] }
        val effect = VibrationEffect.createWaveform(timings, -1)
        val v = get(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(
                effect,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
        }
    }

    fun stop(context: Context) = get(context).cancel()
}
