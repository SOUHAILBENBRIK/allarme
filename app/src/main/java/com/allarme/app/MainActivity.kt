package com.allarme.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import com.allarme.app.ui.theme.LocalIsDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.allarme.app.admin.KioskManager
import com.allarme.app.alarm.Notifications
import com.allarme.app.data.AlarmRepository
import androidx.compose.ui.platform.LocalContext
import com.allarme.app.admin.ProtectionStatus
import com.allarme.app.ui.DeviceOwnerSetupScreen
import com.allarme.app.ui.ProtectionSetupScreen
import com.allarme.app.ui.SettingsPage
import com.allarme.app.ui.SettingsPageScreen
import com.allarme.app.ui.EditAlarmScreen
import com.allarme.app.ui.HomeScreen
import com.allarme.app.ui.theme.AllarmeTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifications.ensureChannels(this)
        KioskManager.prepare(this)
        lifecycleScope.launch { AlarmRepository.rescheduleAll(applicationContext) }

        setContent {
            AllarmeTheme {
                // Status/navigation bar icons follow the app theme, not only the system theme.
                val dark = LocalIsDarkTheme.current
                DisposableEffect(dark) {
                    val transparent = android.graphics.Color.TRANSPARENT
                    val style = if (dark) SystemBarStyle.dark(transparent)
                    else SystemBarStyle.light(transparent, transparent)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                    onDispose { }
                }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
private fun AppRoot() {
    // null = home, 0 = new alarm, > 0 = edit that alarm
    val context = LocalContext.current
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    // First launch (or essentials missing): open the permission setup straight away.
    var showProtection by rememberSaveable { mutableStateOf(!ProtectionStatus.read(context).essentialsOk) }
    var showOwnerSetup by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    val id = editingId
    if (showOwnerSetup) {
        BackHandler { showOwnerSetup = false }
        DeviceOwnerSetupScreen(onBack = { showOwnerSetup = false })
    } else if (settingsPage != null) {
        BackHandler { settingsPage = null }
        SettingsPageScreen(
            page = settingsPage!!,
            onBack = { settingsPage = null },
            onOpenOwnerGuide = { showOwnerSetup = true },
        )
    } else if (showProtection) {
        BackHandler { showProtection = false }
        ProtectionSetupScreen(
            onDone = { showProtection = false },
            onOpenOwnerGuide = { showOwnerSetup = true },
        )
    } else if (id == null) {
        HomeScreen(
            onAdd = { editingId = 0L },
            onEdit = { editingId = it },
            onOpenProtection = { showProtection = true },
            onOpenSettingsPage = { settingsPage = it },
        )
    } else {
        BackHandler { editingId = null }
        EditAlarmScreen(alarmId = id, onDone = { editingId = null })
    }
}
