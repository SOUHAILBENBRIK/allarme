package com.allarme.app.ringing

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.allarme.app.alarm.AlarmController
import com.allarme.app.alarm.AlarmScheduler
import com.allarme.app.alarm.Notifications
import com.allarme.app.data.AlarmDatabase
import com.allarme.app.data.AlarmEntity
import com.allarme.app.ui.theme.AllarmeTheme
import com.allarme.app.ui.theme.LocalUiSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * "Are you awake?" — 60-second countdown with a gentle chime and vibration. Timing out (or a
 * deadline alarm, if this screen is killed) re-rings the alarm with a fresh mission.
 */
class WakeUpCheckActivity : ComponentActivity() {

    private var finishing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)

        setContent {
            AllarmeTheme {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    WakeUpCheckRoute(
                        alarmId = alarmId,
                        onAwake = { awake(alarmId) },
                        onTimeout = { timeout(alarmId) },
                        onNotPending = { finish() },
                    )
                }
            }
        }
    }

    private fun awake(alarmId: Long) {
        if (finishing) return
        finishing = true
        lifecycleScope.launch {
            AlarmController.onWakeUpConfirmed(applicationContext, alarmId)
            finishAndRemoveTask()
        }
    }

    private fun timeout(alarmId: Long) {
        if (finishing) return
        finishing = true
        lifecycleScope.launch {
            if (AlarmController.onWakeUpCheckFailed(applicationContext, alarmId)) {
                startActivity(Notifications.ringingActivityIntent(this@WakeUpCheckActivity, alarmId))
            }
            finishAndRemoveTask()
        }
    }
}

private sealed interface CheckLoad {
    data object Loading : CheckLoad
    data class Loaded(val alarm: AlarmEntity?) : CheckLoad
}

@Composable
private fun WakeUpCheckRoute(
    alarmId: Long,
    onAwake: () -> Unit,
    onTimeout: () -> Unit,
    onNotPending: () -> Unit,
) {
    val context = LocalContext.current
    val load by produceState<CheckLoad>(CheckLoad.Loading, alarmId) {
        value = CheckLoad.Loaded(AlarmDatabase.get(context).alarmDao().getById(alarmId))
    }

    BackHandler(enabled = true) { }

    when (val state = load) {
        CheckLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is CheckLoad.Loaded -> {
            val alarm = state.alarm
            if (alarm == null || alarm.wakeUpCheckAt == 0L) {
                LaunchedEffect(Unit) { onNotPending() }
            } else {
                val deadline = remember(alarm.id) {
                    alarm.wakeUpDeadlineAt.takeIf { it > 0 }
                        ?: (System.currentTimeMillis() + AlarmEntity.WAKE_CHECK_COUNTDOWN_SECONDS * 1_000L)
                }
                WakeUpCheckScreen(deadline = deadline, onAwake = onAwake, onTimeout = onTimeout)
            }
        }
    }
}

@Composable
private fun WakeUpCheckScreen(deadline: Long, onAwake: () -> Unit, onTimeout: () -> Unit) {
    val context = LocalContext.current
    var remaining by remember { mutableIntStateOf(secondsLeft(deadline)) }
    var done by remember { mutableStateOf(false) }

    // Countdown
    LaunchedEffect(deadline) {
        while (!done) {
            remaining = secondsLeft(deadline)
            if (remaining <= 0) {
                done = true
                onTimeout()
                break
            }
            delay(250)
        }
    }

    // Gentle chime + short vibration every 10 seconds, released when the screen goes away.
    val ui = LocalUiSettings.current
    LaunchedEffect(ui.wakeCheckChime, ui.wakeCheckVibration) {
        val tone = if (!ui.wakeCheckChime) null else runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 35) }.getOrNull()
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        try {
            while (!done) {
                tone?.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
                if (ui.wakeCheckVibration) {
                    vibrator.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
                }
                delay(10_000)
            }
        } finally {
            tone?.release()
            vibrator.cancel()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Text("Are you awake?", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        Text(
            "Tap the button before the timer runs out, or the alarm starts again.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { remaining / AlarmEntity.WAKE_CHECK_COUNTDOWN_SECONDS.toFloat() },
                modifier = Modifier.size(200.dp),
                strokeWidth = 14.dp,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text("$remaining", fontSize = 64.sp, fontWeight = FontWeight.Bold)
        }
        Button(
            onClick = {
                if (!done) {
                    done = true
                    onAwake()
                }
            },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().height(96.dp),
        ) { Text("I'm Awake", fontSize = 28.sp, fontWeight = FontWeight.Bold) }
    }
}

private fun secondsLeft(deadline: Long): Int =
    ((deadline - System.currentTimeMillis() + 999) / 1000).toInt().coerceAtLeast(0)
