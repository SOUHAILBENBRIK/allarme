package com.allarme.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val id = editingId
    if (id == null) {
        HomeScreen(onAdd = { editingId = 0L }, onEdit = { editingId = it })
    } else {
        BackHandler { editingId = null }
        EditAlarmScreen(alarmId = id, onDone = { editingId = null })
    }
}
