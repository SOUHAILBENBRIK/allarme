package com.allarme.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.allarme.app.MainActivity
import com.allarme.app.data.AlarmEntity
import java.util.Calendar

/**
 * Every trigger goes through [AlarmManager.setAlarmClock]: it is exact, survives Doze, shows the
 * alarm icon in the status bar, and lets the receiver start a foreground service from background.
 *
 * Each kind of trigger has its own action + data URI, so each one is a distinct PendingIntent and
 * the main alarm, snooze, wake-up check and its deadline can coexist for the same alarm id.
 */
object AlarmScheduler {
    private const val TAG = "AlarmScheduler"

    const val EXTRA_ALARM_ID = "com.allarme.app.extra.ALARM_ID"

    const val ACTION_FIRE = "com.allarme.app.action.FIRE"
    const val ACTION_SNOOZE = "com.allarme.app.action.SNOOZE"
    const val ACTION_RESUME = "com.allarme.app.action.RESUME"
    const val ACTION_TEST = "com.allarme.app.action.TEST"
    const val ACTION_WAKE_CHECK = "com.allarme.app.action.WAKE_CHECK"
    const val ACTION_WAKE_DEADLINE = "com.allarme.app.action.WAKE_DEADLINE"

    /** Calendar.DAY_OF_WEEK (Sunday = 1) → bit index (Monday = 0 … Sunday = 6). */
    fun dayIndex(calendarDayOfWeek: Int): Int = (calendarDayOfWeek + 5) % 7

    fun nextTrigger(alarm: AlarmEntity, from: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = from
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!alarm.isRepeating) {
            if (cal.timeInMillis <= from) cal.add(Calendar.DAY_OF_YEAR, 1)
            return cal.timeInMillis
        }
        repeat(8) {
            if (cal.timeInMillis > from && alarm.repeatsOn(dayIndex(cal.get(Calendar.DAY_OF_WEEK)))) {
                return cal.timeInMillis
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    /** Schedules the next regular occurrence and returns its trigger time. */
    fun schedule(context: Context, alarm: AlarmEntity): Long {
        val at = nextTrigger(alarm)
        setAlarmClock(context, at, receiverIntent(context, ACTION_FIRE, alarm.id))
        Log.i(TAG, "Alarm ${alarm.id} scheduled for $at")
        return at
    }

    /** Fires the regular alarm at a specific time (used to catch up an alarm missed while off). */
    fun scheduleFireAt(context: Context, alarmId: Long, at: Long) =
        setAlarmClock(context, at, receiverIntent(context, ACTION_FIRE, alarmId))

    fun scheduleSnooze(context: Context, alarmId: Long, at: Long) =
        setAlarmClock(context, at, receiverIntent(context, ACTION_SNOOZE, alarmId))

    /** Boot watchdog trampoline: an alarm-clock broadcast may start a mediaPlayback FGS. */
    fun scheduleResume(context: Context, alarmId: Long, at: Long) =
        setAlarmClock(context, at, receiverIntent(context, ACTION_RESUME, alarmId))

    fun scheduleTest(context: Context, alarmId: Long, at: Long) =
        setAlarmClock(context, at, receiverIntent(context, ACTION_TEST, alarmId))

    fun scheduleWakeUpCheck(context: Context, alarmId: Long, at: Long) =
        setAlarmClock(context, at, wakeCheckIntent(context, alarmId))

    fun scheduleWakeUpDeadline(context: Context, alarmId: Long, at: Long) =
        setAlarmClock(context, at, receiverIntent(context, ACTION_WAKE_DEADLINE, alarmId))

    fun cancelMain(context: Context, alarmId: Long) =
        alarmManager(context).cancel(receiverIntent(context, ACTION_FIRE, alarmId))

    fun cancelWakeUpDeadline(context: Context, alarmId: Long) =
        alarmManager(context).cancel(receiverIntent(context, ACTION_WAKE_DEADLINE, alarmId))

    fun cancelAll(context: Context, alarmId: Long) {
        val am = alarmManager(context)
        listOf(ACTION_FIRE, ACTION_SNOOZE, ACTION_RESUME, ACTION_TEST, ACTION_WAKE_DEADLINE)
            .forEach { am.cancel(receiverIntent(context, it, alarmId)) }
        am.cancel(wakeCheckIntent(context, alarmId))
    }

    fun canScheduleExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager(context).canScheduleExactAlarms()

    private fun alarmManager(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun setAlarmClock(context: Context, at: Long, operation: PendingIntent) {
        val am = alarmManager(context)
        if (!canScheduleExact(context)) {
            Log.w(TAG, "Exact alarms not permitted, falling back to inexact alarm")
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            return
        }
        val showIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent), operation)
    }

    private fun receiverIntent(context: Context, action: String, alarmId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            Intent(context, AlarmReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("allarme://alarm/$alarmId"))
                .putExtra(EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun wakeCheckIntent(context: Context, alarmId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            alarmId.toInt(),
            Intent(context, WakeUpCheckReceiver::class.java)
                .setAction(ACTION_WAKE_CHECK)
                .setData(Uri.parse("allarme://wakecheck/$alarmId"))
                .putExtra(EXTRA_ALARM_ID, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
