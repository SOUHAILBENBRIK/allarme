package com.allarme.app.ringing

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.allarme.app.admin.KioskManager
import com.allarme.app.alarm.AlarmController
import com.allarme.app.alarm.AlarmScheduler
import com.allarme.app.data.AlarmDatabase
import com.allarme.app.data.AlarmEntity
import com.allarme.app.data.MissionType
import com.allarme.app.mission.BarcodeMissionView
import com.allarme.app.mission.BarcodeMode
import com.allarme.app.mission.MathMissionView
import com.allarme.app.mission.ShakeMissionView
import com.allarme.app.mission.hasAccelerometer
import com.allarme.app.mission.hasCameraPermission
import com.allarme.app.ui.missionIcon
import com.allarme.app.ui.theme.AllarmeTheme
import com.allarme.app.ui.theme.LocalUiSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen ringing UI. As Device Owner it pins itself with Lock Task Mode (no status bar, home,
 * recents or power menu) and only leaves after the mission is solved or the single snooze is used.
 */
class AlarmRingingActivity : ComponentActivity() {

    companion object {
        @Volatile
        var isVisible: Boolean = false
            private set
    }

    private var alarmId by mutableLongStateOf(-1L)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)

        setContent {
            AllarmeTheme {
                RingingRoute(
                    requestedId = alarmId,
                    onMissionCompleted = ::completeMission,
                    onSnooze = ::snooze,
                    onNothingRinging = ::leave,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (id > 0) alarmId = id
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
    }

    override fun onResume() {
        super.onResume()
        // Enter (or re-enter after a reboot) Lock Task Mode while an alarm is actually ringing.
        lifecycleScope.launch {
            val ringing = AlarmDatabase.get(applicationContext).alarmDao().getRinging()
            if (ringing != null) KioskManager.enterLockTask(this@AlarmRingingActivity)
        }
    }

    override fun onStop() {
        isVisible = false
        super.onStop()
    }

    /** Volume keys must not lower or mute the alarm. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean =
        if (keyCode.isVolumeKey()) true else super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean =
        if (keyCode.isVolumeKey()) true else super.onKeyUp(keyCode, event)

    private fun Int.isVolumeKey() =
        this == KeyEvent.KEYCODE_VOLUME_DOWN || this == KeyEvent.KEYCODE_VOLUME_UP || this == KeyEvent.KEYCODE_VOLUME_MUTE

    private fun completeMission(id: Long) {
        lifecycleScope.launch {
            AlarmController.onMissionCompleted(applicationContext, id)
            leave()
        }
    }

    private fun snooze(id: Long) {
        lifecycleScope.launch {
            if (AlarmController.snooze(applicationContext, id)) leave()
        }
    }

    private fun leave() {
        KioskManager.exitLockTask(this)
        finishAndRemoveTask()
    }
}

private sealed interface RingLoad {
    data object Loading : RingLoad
    data class Loaded(val alarm: AlarmEntity?) : RingLoad
}

@Composable
private fun RingingRoute(
    requestedId: Long,
    onMissionCompleted: (Long) -> Unit,
    onSnooze: (Long) -> Unit,
    onNothingRinging: () -> Unit,
) {
    val context = LocalContext.current
    val load by produceState<RingLoad>(RingLoad.Loading, requestedId) {
        val dao = AlarmDatabase.get(context).alarmDao()
        val byId = if (requestedId > 0) dao.getById(requestedId) else null
        value = RingLoad.Loaded(byId?.takeIf { it.isCurrentlyRinging } ?: dao.getRinging())
    }

    // The ringing screen can never be backed out of.
    BackHandler(enabled = true) { }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.background),
                ),
            ),
    ) {
        when (val state = load) {
            RingLoad.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is RingLoad.Loaded -> {
                val alarm = state.alarm
                if (alarm == null) {
                    LaunchedEffect(Unit) { onNothingRinging() }
                } else {
                    RingingScreen(
                        alarm = alarm,
                        onMissionCompleted = { onMissionCompleted(alarm.id) },
                        onSnooze = { onSnooze(alarm.id) },
                    )
                }
            }
        }
    }
    }
}

private fun resolveMission(context: Context, alarm: AlarmEntity): Pair<MissionType, String?> {
    val userUnlocked = context.getSystemService(UserManager::class.java).isUserUnlocked
    return when (alarm.missionType) {
        MissionType.BARCODE -> when {
            alarm.barcodeValue.isNullOrBlank() -> MissionType.MATH to "No barcode registered — solve math instead"
            !hasCameraPermission(context) -> MissionType.MATH to "Camera permission missing — solve math instead"
            !userUnlocked -> MissionType.MATH to "Phone restarted and still locked — solve math instead"
            else -> MissionType.BARCODE to null
        }
        MissionType.SHAKE ->
            if (hasAccelerometer(context)) MissionType.SHAKE to null
            else MissionType.MATH to "No accelerometer — solve math instead"
        MissionType.MATH -> MissionType.MATH to null
    }
}

@Composable
private fun RingingScreen(
    alarm: AlarmEntity,
    onMissionCompleted: () -> Unit,
    onSnooze: () -> Unit,
) {
    val context = LocalContext.current
    var missionStarted by remember(alarm.id) { mutableStateOf(false) }
    val (mission, fallbackNote) = remember(alarm.id) { resolveMission(context, alarm) }
    val multiplier = alarm.difficultyMultiplier.coerceAtLeast(1)
    val canSnooze = alarm.snoozeEnabled && !alarm.snoozeUsed

    val ui = LocalUiSettings.current
    val is24Hour = ui.is24Hour(context)
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(is24Hour, ui.showSecondsOnRing) {
        while (true) {
            clock = formatClock(is24Hour, ui.showSecondsOnRing)
            delay(if (ui.showSecondsOnRing) 250 else 1_000)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(clock, fontSize = if (missionStarted) 40.sp else 84.sp, fontWeight = FontWeight.Light)
        if (alarm.label.isNotBlank()) {
            Text(alarm.label, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        }
        if (multiplier > 1) {
            AssistChip(onClick = {}, label = { Text("You snoozed — mission ×$multiplier") })
        }
        fallbackNote?.let {
            Text(it, color = MaterialTheme.colorScheme.secondary, textAlign = TextAlign.Center)
        }

        if (!missionStarted) {
            Spacer(Modifier.height(32.dp))
            Icon(
                missionIcon(mission),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.height(64.dp).fillMaxWidth(),
            )
            Text(
                when (mission) {
                    MissionType.MATH -> "Solve ${alarm.mathProblemCount * multiplier} math problems"
                    MissionType.SHAKE -> "Shake your phone ${alarm.shakeTarget * multiplier} times"
                    MissionType.BARCODE -> "Scan your registered barcode"
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = { missionStarted = true },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().height(72.dp),
            ) { Text("Start mission", fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            if (canSnooze) {
                OutlinedButton(
                    onClick = onSnooze,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                ) {
                    Text("Snooze ${alarm.snoozeMinutes.coerceIn(1, AlarmEntity.MAX_SNOOZE_MINUTES)} min (once — next mission ×2)")
                }
            }
        } else {
            when (mission) {
                MissionType.MATH -> MathMissionView(
                    problemCount = alarm.mathProblemCount * multiplier,
                    onCompleted = onMissionCompleted,
                )
                MissionType.SHAKE -> ShakeMissionView(
                    targetShakes = alarm.shakeTarget * multiplier,
                    onCompleted = onMissionCompleted,
                )
                MissionType.BARCODE -> BarcodeMissionView(
                    mode = BarcodeMode.Verify(alarm.barcodeValue.orEmpty()),
                    onResult = { onMissionCompleted() },
                )
            }
        }
    }
}

private fun formatClock(is24Hour: Boolean, withSeconds: Boolean): String {
    val pattern = when {
        is24Hour && withSeconds -> "HH:mm:ss"
        is24Hour -> "HH:mm"
        withSeconds -> "h:mm:ss a"
        else -> "h:mm a"
    }
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
}
