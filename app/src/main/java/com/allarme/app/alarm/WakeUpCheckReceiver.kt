package com.allarme.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/** Fires `wakeUpCheckDelayMinutes` after a mission was completed and shows the 60 s check. */
class WakeUpCheckReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0) return
        val appContext = context.applicationContext

        runAsync {
            // Starts the countdown and arms its exact deadline alarm (survives the screen being left).
            AlarmController.onWakeUpCheckShown(appContext, alarmId) ?: return@runAsync
            Notifications.showWakeCheck(appContext, alarmId)
            try {
                appContext.startActivity(Notifications.wakeCheckActivityIntent(appContext, alarmId))
            } catch (e: Exception) {
                Log.w("WakeUpCheckReceiver", "Direct launch blocked, relying on full-screen intent", e)
            }
        }
    }
}
