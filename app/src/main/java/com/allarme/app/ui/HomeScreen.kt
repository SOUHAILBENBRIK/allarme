package com.allarme.app.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import com.allarme.app.settings.formatAlarmTime
import com.allarme.app.ui.theme.LocalUiSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.allarme.app.BuildConfig
import com.allarme.app.admin.KioskManager
import com.allarme.app.admin.ProtectionStatus
import com.allarme.app.alarm.AlarmScheduler
import com.allarme.app.data.AlarmEntity
import com.allarme.app.data.AlarmRepository
import com.allarme.app.data.MissionType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onOpenProtection: () -> Unit,
    onOpenSettingsPage: (SettingsPage) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val alarms by remember { AlarmRepository.observe(context) }.collectAsState(initial = emptyList())

    // Re-read permission state every time the screen resumes.
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    val status = remember(resumeTick) { ProtectionStatus.read(context) }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }

    val snackbar = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    BackHandler(enabled = drawerState.isOpen) { scope.launch { drawerState.close() } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                SettingsDrawerContent(
                    protection = status,
                    onOpenProtection = {
                        scope.launch { drawerState.close() }
                        onOpenProtection()
                    },
                    onOpenPage = { page ->
                        scope.launch { drawerState.close() }
                        onOpenSettingsPage(page)
                    },
                )
            }
        },
    ) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Allarme", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { scope.launch { drawerState.open() } }) {
                        Icon(Icons.Filled.Menu, contentDescription = "Open settings menu")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add alarm") }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (LocalUiSettings.current.compactList) 8.dp else 12.dp),
        ) {
            item {
                StatusCard(
                    status = status,
                    nextAlarmText = nextAlarmText(alarms, now),
                    onOpenProtection = onOpenProtection,
                )
            }

            if (alarms.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text(
                            "No alarms yet — tap + to create one.\nSwipe an alarm left to delete it.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }

            items(alarms, key = { it.id }) { alarm ->
                SwipeToDeleteAlarm(
                    onDelete = {
                        scope.launch {
                            if (!AlarmRepository.delete(context, alarm)) {
                                snackbar.showSnackbar("This alarm is ringing — finish the mission first")
                                return@launch
                            }
                            val result = snackbar.showSnackbar(
                                message = "Alarm deleted",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                AlarmRepository.restore(context, alarm)
                            }
                        }
                    },
                ) {
                    AlarmRow(
                        alarm = alarm,
                        onClick = { onEdit(alarm.id) },
                        onToggle = { enabled ->
                            scope.launch { AlarmRepository.setEnabled(context, alarm, enabled) }
                        },
                    )
                }
            }

            item { VersionFooter(onDeviceOwnerReleased = { resumeTick++ }) }
        }
    }
    }
}

/** Swipe an alarm card to the left to delete it. */
@Composable
private fun SwipeToDeleteAlarm(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
        positionalThreshold = { distance -> distance * 0.4f },
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CardDefaults.shape)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Delete",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) { content() }
}

@Composable
private fun StatusCard(
    status: ProtectionStatus,
    nextAlarmText: String?,
    onOpenProtection: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                nextAlarmText ?: "No alarm scheduled",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val allOn = status.enabledCount == status.totalCount
            StatusLine(
                ok = status.essentialsOk,
                text = when {
                    !status.essentialsOk -> "Your alarm may not ring — permissions missing"
                    allOn -> "Alarm protection fully on"
                    else -> "Protection ${status.enabledCount}/${status.totalCount} — anti-cheat not complete"
                },
            )
            if (status.deviceOwner) {
                StatusLine(ok = true, text = "Maximum protection (Device Owner) active")
            }
            if (!allOn) {
                Button(onClick = onOpenProtection, modifier = Modifier.fillMaxWidth()) {
                    Text("Set up alarm protection")
                }
            } else {
                TextButton(onClick = onOpenProtection) { Text("Review permissions") }
            }
        }
    }
}

@Composable
private fun StatusLine(ok: Boolean, text: String, onFix: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (ok) Color(0xFF66BB6A) else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (!ok && onFix != null) TextButton(onClick = onFix) { Text("Fix") }
    }
}

@Composable
private fun AlarmRow(alarm: AlarmEntity, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (alarm.isCurrentlyRinging) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
    ) {
        val ui = LocalUiSettings.current
        val compact = ui.compactList
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = if (compact) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    formatAlarmTime(alarm.hour, alarm.minute, ui.is24Hour(LocalContext.current)),
                    fontSize = if (compact) 28.sp else 40.sp,
                    fontWeight = FontWeight.Light,
                    color = if (alarm.isEnabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        missionIcon(alarm.missionType),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        listOf(alarm.label.takeIf { it.isNotBlank() }, repeatSummary(alarm.repeatDays), missionSummary(alarm))
                            .filterNotNull()
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (alarm.hasActiveSession) {
                    Text(
                        when {
                            alarm.isCurrentlyRinging -> "Ringing now"
                            alarm.snoozeUntil > 0 -> "Snoozed"
                            else -> "Wake-up check pending"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Switch(checked = alarm.isEnabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun VersionFooter(onDeviceOwnerReleased: () -> Unit) {
    val context = LocalContext.current
    var taps by remember { mutableIntStateOf(0) }
    var lastTapAt by remember { mutableLongStateOf(0L) }
    var confirm by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clickable {
                    val now = System.currentTimeMillis()
                    taps = if (now - lastTapAt > 2_000) 1 else taps + 1
                    lastTapAt = now
                    when {
                        taps >= 7 -> {
                            taps = 0
                            confirm = true
                        }
                        taps >= 4 -> Toast.makeText(
                            context, "${7 - taps} more taps for developer reset", Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                .padding(12.dp),
        )
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Remove Device Owner?") },
            text = {
                Text(
                    "Lock Task Mode will stop protecting the alarm and the app can be uninstalled. " +
                        "Re-run the ADB set-device-owner command to restore it.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    val released = KioskManager.releaseDeviceOwner(context)
                    Toast.makeText(
                        context,
                        if (released) "Device Owner removed" else "This app is not Device Owner",
                        Toast.LENGTH_LONG,
                    ).show()
                    onDeviceOwnerReleased()
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

fun missionIcon(type: MissionType): ImageVector = when (type) {
    MissionType.MATH -> Icons.Filled.Calculate
    MissionType.BARCODE -> Icons.Filled.QrCodeScanner
    MissionType.SHAKE -> Icons.Filled.Vibration
}

private fun missionSummary(alarm: AlarmEntity): String = when (alarm.missionType) {
    MissionType.MATH -> "${alarm.mathProblemCount} problems"
    MissionType.SHAKE -> "${alarm.shakeTarget} shakes"
    MissionType.BARCODE -> "Barcode"
}

private val DAY_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

fun repeatSummary(days: Int): String = when (days) {
    0 -> "Once"
    AlarmEntity.EVERY_DAY -> "Every day"
    AlarmEntity.WEEKDAYS -> "Weekdays"
    AlarmEntity.WEEKENDS -> "Weekends"
    else -> DAY_SHORT.filterIndexed { i, _ -> (days and (1 shl i)) != 0 }.joinToString(", ")
}

private fun nextAlarmText(alarms: List<AlarmEntity>, now: Long): String? {
    val next = alarms.filter { it.isEnabled && it.nextTriggerAt > now }.minOfOrNull { it.nextTriggerAt } ?: return null
    return "Next alarm in ${formatDuration(next - now)}"
}

fun formatDuration(millis: Long): String {
    val totalMinutes = (millis + 59_999) / 60_000
    val days = totalMinutes / (60 * 24)
    val hours = (totalMinutes / 60) % 24
    val minutes = totalMinutes % 60
    return buildList {
        if (days > 0) add("$days d")
        if (hours > 0) add("$hours h")
        if (minutes > 0 || (days == 0L && hours == 0L)) add("$minutes min")
    }.joinToString(" ")
}
