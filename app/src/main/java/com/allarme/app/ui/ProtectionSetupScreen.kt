package com.allarme.app.ui

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.allarme.app.admin.MyDeviceAdminReceiver
import com.allarme.app.admin.OemAutoStart
import com.allarme.app.admin.ProtectionStatus

/**
 * First-run permission flow for any user. Every button opens Android's own prompt or the exact
 * Settings page for that permission; the list re-checks itself when you come back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProtectionSetupScreen(onDone: () -> Unit, onOpenOwnerGuide: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val status = remember(tick) { ProtectionStatus.read(context) }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) openAppSettings(context, Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        tick++
    }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (!it) openAppSettings(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
        tick++
    }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Alarm protection") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Allarme needs a few permissions so your alarm always rings and can't be skipped. " +
                    "Each button opens Android's own permission screen.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("${status.enabledCount} of ${status.totalCount} enabled", fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(
                progress = { status.enabledCount / status.totalCount.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle("Needed for the alarm to ring")
            PermissionItem(
                granted = status.notifications,
                title = "Notifications",
                description = "Shows the alarm and keeps it running.",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppSettings(context, Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    }
                },
            )
            PermissionItem(
                granted = status.exactAlarms,
                title = "Alarms & reminders",
                description = "Rings at the exact minute, even in battery saver.",
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        openAppSettings(context, Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    }
                },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                PermissionItem(
                    granted = status.fullScreenIntent,
                    title = "Full-screen alarm",
                    description = "Shows the alarm over the lock screen.",
                    onClick = { openAppSettings(context, Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT) },
                )
            }
            PermissionItem(
                granted = status.overlay,
                title = "Display over other apps",
                description = "Lets the alarm screen come back if you switch away from it.",
                onClick = { openAppSettings(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION) },
            )
            PermissionItem(
                granted = status.batteryUnrestricted,
                title = "Unrestricted battery",
                description = "Stops the phone's power saver from killing the alarm at night.",
                onClick = {
                    @Suppress("BatteryLife")
                    openAppSettings(context, Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                },
            )

            if (OemAutoStart.isNeeded) {
                PermissionItem(
                    granted = status.autoStart,
                    title = "Auto-launch (${Build.MANUFACTURER})",
                    description = "Your phone stops apps from starting after a restart. Without this, " +
                        "turning the phone off would silence the alarm. " + OemAutoStart.hint,
                    buttonText = "Open",
                    onClick = { OemAutoStart.open(context) },
                    secondaryText = if (status.autoStart) "Undo" else "I did it",
                    onSecondary = {
                        OemAutoStart.setConfirmed(context, !status.autoStart)
                        tick++
                    },
                )
            }

            SectionTitle("Anti-cheat")
            PermissionItem(
                granted = status.accessibility,
                title = "Block escape while ringing",
                description = "While an alarm rings, closes the power menu, notification shade and " +
                    "other apps. Turn on \"Allarme alarm lock\" in Accessibility.",
                onClick = { showAccessibilityDisclosure = true },
            )
            PermissionItem(
                granted = status.deviceAdmin,
                title = "Prevent uninstall",
                description = "Allarme can't be uninstalled to skip an alarm until you turn this off.",
                onClick = {
                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, MyDeviceAdminReceiver.component(context))
                        .putExtra(
                            DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "Stops Allarme from being uninstalled while you are trying to skip an alarm.",
                        )
                    context.startActivity(intent)
                },
            )
            PermissionItem(
                granted = status.camera,
                title = "Camera",
                description = "Needed only for the barcode mission.",
                optional = true,
                onClick = { cameraLauncher.launch(Manifest.permission.CAMERA) },
            )

            SectionTitle("Maximum protection (optional)")
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (status.deviceOwner) "Device Owner mode is active."
                        else "Device Owner mode also blocks the power menu at system level. " +
                            "It needs a computer once (no app can request it with a pop-up).",
                    )
                    OutlinedButton(onClick = onOpenOwnerGuide) { Text("Show how") }
                }
            }

            Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text(if (status.essentialsOk) "Done" else "Continue anyway")
            }
        }
    }

    if (showAccessibilityDisclosure) {
        AlertDialog(
            onDismissRequest = { showAccessibilityDisclosure = false },
            title = { Text("Use Accessibility to block escape?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Allarme uses the Accessibility service only while an alarm is ringing, to close " +
                            "the power menu, notification shade and other apps so you can't skip your " +
                            "wake-up mission. It does not read what's on your screen and does not " +
                            "collect or share any data.",
                    )
                    Text(
                        "On the next screen, open \"Allarme alarm lock\" (under Installed apps / Downloaded " +
                            "apps) and turn it on. If the switch is greyed out, go to App info → ⋮ → " +
                            "\"Allow restricted settings\" first.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showAccessibilityDisclosure = false
                    openSettings(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { Text("Agree & open") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showAccessibilityDisclosure = false
                        openAppSettings(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    }) { Text("App info") }
                    TextButton(onClick = { showAccessibilityDisclosure = false }) { Text("No thanks") }
                }
            },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun PermissionItem(
    granted: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit,
    optional: Boolean = false,
    buttonText: String = "Allow",
    secondaryText: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = if (granted) "Enabled" else "Not enabled",
                tint = if (granted) Color(0xFF66BB6A) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (optional) "$title (optional)" else title,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (secondaryText != null && onSecondary != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (granted) {
                            TextButton(onClick = onClick) { Text(buttonText) }
                        }
                        TextButton(onClick = onSecondary) { Text(secondaryText) }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            if (granted) {
                Text("On", color = Color(0xFF66BB6A), fontWeight = FontWeight.Bold)
            } else {
                FilledTonalButton(onClick = onClick) { Text(buttonText) }
            }
        }
    }
}

/** Opens a per-app Settings page, adding the package as data or extra as each action expects. */
private fun openAppSettings(context: Context, action: String) {
    val pkg = context.packageName
    val intent = when (action) {
        Settings.ACTION_APP_NOTIFICATION_SETTINGS ->
            Intent(action).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        else -> Intent(action, Uri.parse("package:$pkg"))
    }
    openSettings(context, intent)
}

private fun openSettings(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
            Toast.makeText(context, "Find the permission in App info", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}
