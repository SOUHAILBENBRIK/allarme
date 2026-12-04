package com.allarme.app.ui

import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.allarme.app.alarm.AlarmScheduler
import com.allarme.app.data.AlarmEntity
import com.allarme.app.data.AlarmRepository
import com.allarme.app.data.MissionType
import com.allarme.app.mission.BarcodeMissionView
import com.allarme.app.mission.BarcodeMode
import com.allarme.app.ui.theme.LocalUiSettings
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun EditAlarmScreen(alarmId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val loaded by produceState<AlarmEntity?>(initialValue = null, alarmId) {
        value = if (alarmId > 0) AlarmRepository.get(context, alarmId) ?: AlarmEntity() else AlarmEntity()
    }
    val initial = loaded
    if (initial == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    } else {
        EditAlarmContent(initial = initial, onDone = onDone)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditAlarmContent(initial: AlarmEntity, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNew = initial.id == 0L

    var draft by remember(initial.id) { mutableStateOf(initial) }
    val timeState = rememberTimePickerState(
        initialHour = initial.hour,
        initialMinute = initial.minute,
        is24Hour = LocalUiSettings.current.is24Hour(context),
    )
    var showScanner by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val preview = rememberPreviewPlayer()

    val songPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                Toast.makeText(context, "Could not keep access to this file", Toast.LENGTH_LONG).show()
            }
            val title = DocumentFile.fromSingleUri(context, uri)?.name?.substringBeforeLast('.') ?: "Selected song"
            preview.stop()
            draft = draft.copy(ringtoneUri = uri.toString(), ringtoneTitle = title)
        }
    }

    if (showScanner) {
        BackHandler { showScanner = false }
        Scaffold { padding ->
            BarcodeMissionView(
                mode = BarcodeMode.Register,
                onResult = { value ->
                    draft = draft.copy(barcodeValue = value)
                    showScanner = false
                    Toast.makeText(context, "Barcode saved: $value", Toast.LENGTH_SHORT).show()
                },
                onCancel = { showScanner = false },
                modifier = Modifier.padding(padding),
            )
        }
        return
    }

    fun finalAlarm() = draft.copy(
        hour = timeState.hour,
        minute = timeState.minute,
        label = draft.label.trim(),
        isEnabled = true,
    )

    fun validate(): Boolean {
        if (draft.missionType == MissionType.BARCODE && draft.barcodeValue.isNullOrBlank()) {
            Toast.makeText(context, "Scan a barcode first", Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "New alarm" else "Edit alarm") },
                navigationIcon = {
                    IconButton(onClick = {
                        preview.stop()
                        onDone()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    if (!isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = timeState)
            }

            OutlinedTextField(
                value = draft.label,
                onValueChange = { draft = draft.copy(label = it.take(40)) },
                label = { Text("Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Section("Repeat") {
                DayPicker(days = draft.repeatDays, onChange = { draft = draft.copy(repeatDays = it) })
                Text(repeatSummary(draft.repeatDays), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Section("Sound") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        draft.ringtoneTitle ?: "Default alarm sound",
                        modifier = Modifier.padding(start = 8.dp).weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(onClick = {
                        if (preview.isPlaying) {
                            preview.stop()
                        } else {
                            preview.play(draft.ringtoneUri?.let(Uri::parse) ?: defaultAlarmUri(context))
                        }
                    }) {
                        Icon(
                            if (preview.isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = if (preview.isPlaying) "Stop preview" else "Play preview",
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { songPicker.launch(arrayOf("audio/*")) }) { Text("Choose song") }
                    if (draft.ringtoneUri != null) {
                        TextButton(onClick = {
                            preview.stop()
                            draft = draft.copy(ringtoneUri = null, ringtoneTitle = null)
                        }) { Text("Use default") }
                    }
                }
                SwitchRow("Vibrate", draft.vibrate) { draft = draft.copy(vibrate = it) }
            }

            Section("Wake-up mission") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MissionType.entries.forEach { type ->
                        FilterChip(
                            selected = draft.missionType == type,
                            onClick = { draft = draft.copy(missionType = type) },
                            label = { Text(type.displayName) },
                            leadingIcon = { Icon(missionIcon(type), contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                    }
                }
                when (draft.missionType) {
                    MissionType.MATH -> LabeledSlider(
                        label = "Problems to solve: ${draft.mathProblemCount}",
                        value = draft.mathProblemCount.toFloat(),
                        range = 1f..10f,
                        steps = 8,
                        onChange = { draft = draft.copy(mathProblemCount = it.roundToInt()) },
                    )
                    MissionType.SHAKE -> LabeledSlider(
                        label = "Shakes required: ${draft.shakeTarget}",
                        value = draft.shakeTarget.toFloat(),
                        range = 10f..100f,
                        steps = 17,
                        onChange = { draft = draft.copy(shakeTarget = (it / 5f).roundToInt() * 5) },
                    )
                    MissionType.BARCODE -> {
                        Text(
                            draft.barcodeValue?.let { "Registered barcode: $it" } ?: "No barcode registered yet",
                            color = if (draft.barcodeValue == null) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        FilledTonalButton(onClick = {
                            preview.stop()
                            showScanner = true
                        }) { Text(if (draft.barcodeValue == null) "Scan barcode" else "Scan a different barcode") }
                    }
                }
            }

            Section("Snooze") {
                SwitchRow("Allow one snooze (doubles the mission)", draft.snoozeEnabled) {
                    draft = draft.copy(snoozeEnabled = it)
                }
                if (draft.snoozeEnabled) {
                    LabeledSlider(
                        label = "Snooze length: ${draft.snoozeMinutes} min",
                        value = draft.snoozeMinutes.toFloat(),
                        range = 1f..AlarmEntity.MAX_SNOOZE_MINUTES.toFloat(),
                        steps = AlarmEntity.MAX_SNOOZE_MINUTES - 2,
                        onChange = { draft = draft.copy(snoozeMinutes = it.roundToInt()) },
                    )
                }
            }

            Section("Check if I woke up") {
                SwitchRow("Ask \"Are you awake?\" after the mission", draft.wakeUpCheckEnabled) {
                    draft = draft.copy(wakeUpCheckEnabled = it)
                }
                if (draft.wakeUpCheckEnabled) {
                    LabeledSlider(
                        label = "Check after ${draft.wakeUpCheckDelayMinutes} min (60 s to answer)",
                        value = draft.wakeUpCheckDelayMinutes.toFloat(),
                        range = 1f..30f,
                        steps = 28,
                        onChange = { draft = draft.copy(wakeUpCheckDelayMinutes = it.roundToInt()) },
                    )
                }
            }

            Button(
                onClick = {
                    if (!validate()) return@Button
                    preview.stop()
                    scope.launch {
                        val saved = AlarmRepository.save(context, finalAlarm())
                        Toast.makeText(
                            context,
                            "Alarm set for ${formatDuration(saved.nextTriggerAt - System.currentTimeMillis())} from now",
                            Toast.LENGTH_SHORT,
                        ).show()
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }

            OutlinedButton(
                onClick = {
                    if (!validate()) return@OutlinedButton
                    preview.stop()
                    scope.launch {
                        val saved = AlarmRepository.save(context, finalAlarm())
                        AlarmScheduler.scheduleTest(context, saved.id, System.currentTimeMillis() + 10_000)
                        Toast.makeText(context, "Test ring in 10 seconds — lock the screen", Toast.LENGTH_LONG).show()
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save & test ring in 10 s") }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete alarm?") },
            text = {
                if (initial.snoozeUntil > 0 || initial.wakeUpCheckAt > 0) {
                    Text("Its pending snooze / wake-up check will be cancelled too.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    preview.stop()
                    scope.launch {
                        if (AlarmRepository.delete(context, initial)) {
                            onDone()
                        } else {
                            Toast.makeText(
                                context, "This alarm is ringing — finish the mission first", Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column {
        Text(label)
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun DayPicker(days: Int, onChange: (Int) -> Unit) {
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        letters.forEachIndexed { index, letter ->
            val selected = (days and (1 shl index)) != 0
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    )
                    .clickable { onChange(days xor (1 shl index)) },
            ) {
                Text(
                    letter,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

private fun defaultAlarmUri(context: Context): Uri =
    RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
        ?: Settings.System.DEFAULT_ALARM_ALERT_URI

/** Song preview on the media stream, so it plays at normal volume (not the forced alarm volume). */
private class PreviewPlayer(context: Context) {
    var isPlaying by mutableStateOf(false)
        private set

    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true,
        )
        .build()
        .apply {
            repeatMode = Player.REPEAT_MODE_ONE
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    this@PreviewPlayer.isPlaying = false
                    Toast.makeText(context, "Cannot play this file", Toast.LENGTH_SHORT).show()
                }
            })
        }

    fun play(uri: Uri) {
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.play()
        isPlaying = true
    }

    fun stop() {
        player.stop()
        isPlaying = false
    }

    fun release() = player.release()
}

@Composable
private fun rememberPreviewPlayer(): PreviewPlayer {
    val context = LocalContext.current
    val player = remember { PreviewPlayer(context) }
    DisposableEffect(player) { onDispose { player.release() } }
    return player
}
