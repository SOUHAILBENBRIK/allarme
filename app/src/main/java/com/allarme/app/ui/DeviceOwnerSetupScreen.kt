package com.allarme.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.allarme.app.admin.KioskManager

private const val SET_OWNER_COMMAND =
    "adb shell dpm set-device-owner com.allarme.app/.admin.MyDeviceAdminReceiver"

/**
 * Android has no runtime prompt for Device Owner: it can only be set over ADB (or during factory
 * setup). This screen walks through the steps and opens the right Settings page for each one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceOwnerSetupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        resumeTick++
        onPauseOrDispose { }
    }
    val isOwner = remember(resumeTick) { KioskManager.isDeviceOwner(context) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Device Owner setup") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
            OwnerStatusBanner(isOwner)

            Text(
                "Android doesn't let any app ask for Device Owner with a pop-up. You give it once " +
                    "from a computer over USB; after that it stays through reboots and updates. " +
                    "Each step below has a button that opens the right screen.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SetupStep(
                number = 1,
                title = "Turn on Developer options",
                body = "Open \"About phone\" (on Realme: About phone → Version) and tap " +
                    "\"Build number\" 7 times until it says you are a developer.",
                buttonText = "Open About phone",
                onClick = { openSettings(context, Settings.ACTION_DEVICE_INFO_SETTINGS) },
            )
            SetupStep(
                number = 2,
                title = "Turn on USB debugging",
                body = "In Developer options, enable \"USB debugging\". On Realme/OPPO also enable " +
                    "\"Disable permission monitoring\"; on Xiaomi enable \"USB debugging (Security settings)\". " +
                    "Plug the phone into the computer and accept \"Allow USB debugging?\".",
                buttonText = "Open Developer options",
                onClick = { openSettings(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) },
            )
            SetupStep(
                number = 3,
                title = "Remove every account (temporarily)",
                body = "Android refuses Device Owner while any account exists. Remove Google, " +
                    "Realme/HeyTap, Samsung, Xiaomi and other accounts. Your data stays in the cloud. " +
                    "Also remove any work profile, App Clone or second user.",
                buttonText = "Open Accounts",
                onClick = { openSettings(context, Settings.ACTION_SYNC_SETTINGS) },
            )
            CommandStep(context)
            SetupStep(
                number = 5,
                title = "Add your accounts back",
                body = "Once this screen says \"Device Owner active\", add your accounts again. " +
                    "Device Owner stays set.",
                buttonText = "Open Accounts",
                onClick = { openSettings(context, Settings.ACTION_SYNC_SETTINGS) },
            )
            SetupStep(
                number = 6,
                title = "Keep it running at night",
                body = "Set Allarme's battery usage to \"Unrestricted\" / allow background activity " +
                    "so the phone's power saver never stops the alarm.",
                buttonText = "Open app settings",
                onClick = {
                    openSettings(
                        context,
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:${context.packageName}"),
                    )
                },
            )

            Text(
                "To undo it later: tap the version text on the home screen 7 times.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun OwnerStatusBanner(isOwner: Boolean) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isOwner) Color(0xFF1B3A20) else MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (isOwner) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (isOwner) Color(0xFF66BB6A) else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                if (isOwner) "Device Owner active — the alarm can't be escaped."
                else "Not Device Owner yet — follow the steps below.",
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    body: String,
    buttonText: String? = null,
    onClick: (() -> Unit)? = null,
    extra: @Composable (() -> Unit)? = null,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                ) {
                    Text("$number", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(body)
            extra?.invoke()
            if (buttonText != null && onClick != null) {
                FilledTonalButton(onClick = onClick) { Text(buttonText) }
            }
        }
    }
}

@Composable
private fun CommandStep(context: Context) {
    SetupStep(
        number = 4,
        title = "Run the command on your computer",
        body = "With the phone plugged in, open PowerShell in the project folder and run:",
        extra = {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    SelectionContainer(Modifier.weight(1f).padding(vertical = 12.dp)) {
                        Text(
                            SET_OWNER_COMMAND,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    IconButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)
                            .setPrimaryClip(ClipData.newPlainText("adb command", SET_OWNER_COMMAND))
                        Toast.makeText(context, "Command copied", Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy command") }
                }
            }
            Text(
                "If adb isn't found, run first:  \$env:Path += \";\$env:LOCALAPPDATA\\Android\\Sdk\\platform-tools\"\n" +
                    "Success looks like: \"Success: Device owner set to package…\". Then come back here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

private fun openSettings(context: Context, action: String, data: android.net.Uri? = null) {
    val intent = Intent(action).apply {
        if (data != null) setData(data)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Opening main Settings instead", Toast.LENGTH_SHORT).show()
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
