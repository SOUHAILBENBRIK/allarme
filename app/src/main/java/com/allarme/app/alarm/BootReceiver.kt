package com.allarme.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.allarme.app.admin.KioskManager
import com.allarme.app.data.AlarmDatabase

/**
 * Hard-reboot watchdog. Runs on LOCKED_BOOT_COMPLETED (before the PIN is entered, thanks to the
 * device-protected database) and again on BOOT_COMPLETED / app update / clock changes.
 *
 * - An alarm that was ringing when the phone died rings again within ~2 seconds.
 * - A pending snooze or wake-up check is re-armed.
 * - A regular alarm missed while the phone was off (≤ 2 h ago) rings immediately.
 * - All enabled alarms are rescheduled.
 *
 * Android 15 forbids starting a mediaPlayback foreground service straight from BOOT_COMPLETED,
 * so resumes go through a 2-second setAlarmClock trampoline instead.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        Log.i(TAG, "Watchdog triggered by ${intent.action}")

        runAsync {
            KioskManager.prepare(appContext)
            Notifications.ensureChannels(appContext)

            val dao = AlarmDatabase.get(appContext).alarmDao()
            val now = System.currentTimeMillis()

            for (alarm in dao.getAll()) {
                when {
                    alarm.isCurrentlyRinging ->
                        AlarmScheduler.scheduleResume(appContext, alarm.id, now + RESUME_DELAY_MS)

                    alarm.snoozeUntil > 0 ->
                        AlarmScheduler.scheduleSnooze(
                            appContext, alarm.id, maxOf(alarm.snoozeUntil, now + RESUME_DELAY_MS),
                        )

                    alarm.wakeUpCheckAt > 0 ->
                        AlarmScheduler.scheduleWakeUpCheck(
                            appContext, alarm.id, maxOf(alarm.wakeUpCheckAt, now + RESUME_DELAY_MS + 1_000),
                        )
                }

                if (alarm.isEnabled) {
                    val missed = alarm.nextTriggerAt in (now - MISSED_WINDOW_MS)..now
                    if (missed && !alarm.hasActiveSession) {
                        Log.i(TAG, "Alarm ${alarm.id} was missed while powered off, ringing now")
                        AlarmScheduler.scheduleFireAt(appContext, alarm.id, now + RESUME_DELAY_MS)
                    } else {
                        dao.update(alarm.copy(nextTriggerAt = AlarmScheduler.schedule(appContext, alarm)))
                    }
                }
            }
        }
    }

    private companion object {
        const val TAG = "BootReceiver"
        const val RESUME_DELAY_MS = 2_000L
        const val MISSED_WINDOW_MS = 2 * 60 * 60 * 1000L
    }
}
