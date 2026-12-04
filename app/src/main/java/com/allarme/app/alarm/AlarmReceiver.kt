package com.allarme.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the regular alarm, snooze, boot-resume, test and wake-up-deadline triggers. */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val action = intent.action ?: return
        if (alarmId <= 0) return
        val appContext = context.applicationContext

        runAsync {
            when (action) {
                AlarmScheduler.ACTION_WAKE_DEADLINE ->
                    AlarmController.onWakeUpCheckFailed(appContext, alarmId)

                AlarmScheduler.ACTION_FIRE,
                AlarmScheduler.ACTION_SNOOZE,
                AlarmScheduler.ACTION_RESUME,
                AlarmScheduler.ACTION_TEST ->
                    AlarmController.handleTrigger(appContext, alarmId, action)
            }
        }
    }
}
