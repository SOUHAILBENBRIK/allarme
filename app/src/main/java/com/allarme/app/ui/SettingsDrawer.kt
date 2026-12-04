package com.allarme.app.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.allarme.app.BuildConfig
import com.allarme.app.admin.ProtectionStatus
import com.allarme.app.alarm.Notifications
import com.allarme.app.settings.AccentColor
import com.allarme.app.settings.AppSettings
import com.allarme.app.settings.ClockFormat
import com.allarme.app.settings.ThemeMode
import com.allarme.app.settings.UiSettings
import com.allarme.app.ui.theme.LocalIsDarkTheme
import com.allarme.app.ui.theme.LocalUiSettings

/** Content of the home screen's navigation drawer: theme, display, notifications, permissions. */
@Composable
fun SettingsDrawerContent(
    protection: ProtectionStatus,
    onOpenProtection: () -> Unit,
    onOpenOwnerGuide: () -> Unit,
) {
    val context = LocalContext.current
    val settings = LocalUiSettings.current
    val update: ((UiSettings) -> UiSettings) -> Unit = { AppSettings.update(context, it) }

    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .padding(vertical = 16.dp),
    ) {
        // Header
        Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            ) {
                Icon(Icons.Filled.Alarm, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Allarme", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Settings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // ------------------------------------------------------------------ Appearance
        DrawerSection(Icons.Filled.Palette, "Theme & style")
        DrawerLabel("Theme")
        ChipRow {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.themeMode == mode,
                    onClick = { update { it.copy(themeMode = mode) } },
                    label = { Text(mode.label) },
                )
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SwitchItem(
                title = "Material You colors",
                subtitle = "Use colors from your wallpaper",
                checked = settings.dynamicColor,
                onChange = { v -> update { it.copy(dynamicColor = v) } },
            )
        }
        DrawerLabel(if (settings.dynamicColor) "Accent color (off while Material You is on)" else "Accent color")
        AccentPicker(
            selected = settings.accent,
            enabled = !settings.dynamicColor,
            onSelect = { accent -> update { it.copy(accent = accent) } },
        )
        SwitchItem(
            title = "Pure black (AMOLED)",
            subtitle = if (LocalIsDarkTheme.current) "Black backgrounds save battery on OLED screens"
            else "Applies when the dark theme is used",
            checked = settings.pureBlack,
            onChange = { v -> update { it.copy(pureBlack = v) } },
        )

        DrawerDivider()

        // ------------------------------------------------------------------ Display
        DrawerSection(Icons.Filled.ViewAgenda, "Display")
        DrawerLabel("Clock format")
        ChipRow {
            ClockFormat.entries.forEach { format ->
                FilterChip(
                    selected = settings.clockFormat == format,
                    onClick = { update { it.copy(clockFormat = format) } },
                    label = { Text(format.label) },
                )
            }
        }
        SwitchItem(
            title = "Compact alarm list",
            subtitle = "Smaller cards, more alarms on screen",
            checked = settings.compactList,
            onChange = { v -> update { it.copy(compactList = v) } },
        )
        SwitchItem(
            title = "Seconds on alarm screen",
            subtitle = "Show a ticking clock while ringing",
            checked = settings.showSecondsOnRing,
            onChange = { v -> update { it.copy(showSecondsOnRing = v) } },
        )

        DrawerDivider()

        // ------------------------------------------------------------------ Notifications
        DrawerSection(Icons.Filled.NotificationsActive, "Notifications & sounds")
        SwitchItem(
            title = "Wake-up check chime",
            subtitle = "Soft beep every 10 s during \"Are you awake?\"",
            checked = settings.wakeCheckChime,
            onChange = { v -> update { it.copy(wakeCheckChime = v) } },
        )
        SwitchItem(
            title = "Wake-up check vibration",
            subtitle = "Short buzz every 10 s during \"Are you awake?\"",
            checked = settings.wakeCheckVibration,
            onChange = { v -> update { it.copy(wakeCheckVibration = v) } },
        )
        LinkItem("Alarm notification settings", "Ringing alarm channel in Android settings") {
            openChannelSettings(context, Notifications.CHANNEL_RINGING)
        }
        LinkItem("Wake-up check notification", "Wake-up check channel in Android settings") {
            openChannelSettings(context, Notifications.CHANNEL_WAKE_CHECK)
        }
        LinkItem("All app notifications", "Allow, block or customise every notification") {
            openSafely(
                context,
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }

        DrawerDivider()

        // ------------------------------------------------------------------ Permissions
        DrawerSection(Icons.Filled.Shield, "Permissions & protection")
        LinkItem(
            title = "Alarm protection",
            subtitle = "${protection.enabledCount} of ${protection.totalCount} permissions enabled" +
                if (!protection.essentialsOk) " — alarm may not ring" else "",
            warning = !protection.essentialsOk,
            onClick = onOpenProtection,
        )
        LinkItem(
            title = "Maximum protection",
            subtitle = if (protection.deviceOwner) "Device Owner active" else "Device Owner setup with a computer",
            icon = Icons.Filled.Security,
            onClick = onOpenOwnerGuide,
        )
        LinkItem("App info", "Battery, storage and all Android permissions") {
            openSafely(
                context,
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
            )
        }

        DrawerDivider()

        // ------------------------------------------------------------------ About
        DrawerSection(Icons.Filled.Info, "About")
        LinkItem(
            title = "Reset look & feel",
            subtitle = "Restore default theme and display settings",
            icon = Icons.Filled.RestartAlt,
        ) { AppSettings.reset(context) }
        Text(
            "Version ${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun DrawerSection(icon: ImageVector, title: String) {
    Row(
        Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun DrawerLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
    )
}

@Composable
private fun DrawerDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun SwitchItem(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LinkItem(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    warning: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (warning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentPicker(selected: AccentColor, enabled: Boolean, onSelect: (AccentColor) -> Unit) {
    FlowRow(
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.4f),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AccentColor.entries.forEach { accent ->
            val color = Color(accent.argb)
            val isSelected = accent == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .background(color, CircleShape)
                    .border(
                        width = if (isSelected) 3.dp else 0.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                        shape = CircleShape,
                    )
                    .clickable(enabled = enabled) { onSelect(accent) },
            ) {
                if (isSelected) {
                    Icon(Icons.Filled.Check, contentDescription = accent.label, tint = Color.Black, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
}

private fun openChannelSettings(context: Context, channelId: String) {
    Notifications.ensureChannels(context)
    openSafely(
        context,
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, channelId),
    )
}

private fun openSafely(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS))
    }
}
