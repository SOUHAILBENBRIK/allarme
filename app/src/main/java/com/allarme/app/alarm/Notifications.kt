package com.allarme.app.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import com.allarme.app.R
import com.allarme.app.ringing.AlarmRingingActivity
import com.allarme.app.ringing.WakeUpCheckActivity

object Notifications {
    const val CHANNEL_RINGING = "alarm_ringing"
    const val CHANNEL_WAKE_CHECK = "wake_check"
    const val ID_RINGING = 1001
    const val ID_WAKE_CHECK = 1002

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    fun ensureChannels(context: Context) {
        val nm = manager(context)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RINGING, "Ringing alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Full-screen alarm while a mission is pending"
                setSound(null, null) // ExoPlayer plays the sound
                enableVibration(false) // the service pulses the vibrator itself
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_WAKE_CHECK, "Wake-up check", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "\"Are you awake?\" check a few minutes after the alarm"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    fun ringingActivityIntent(context: Context, alarmId: Long): Intent =
        Intent(context, AlarmRingingActivity::class.java)
            .putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun wakeCheckActivityIntent(context: Context, alarmId: Long): Intent =
        Intent(context, WakeUpCheckActivity::class.java)
            .putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun ringing(context: Context, alarmId: Long, label: String?): Notification {
        ensureChannels(context)
        val pi = PendingIntent.getActivity(
            context,
            ID_RINGING,
            ringingActivityIntent(context, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("Wake up!")
            .setContentText(if (label.isNullOrBlank()) "Complete your mission to stop the alarm" else label)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    @SuppressLint("MissingPermission")
    fun showWakeCheck(context: Context, alarmId: Long) {
        ensureChannels(context)
        val pi = PendingIntent.getActivity(
            context,
            ID_WAKE_CHECK,
            wakeCheckActivityIntent(context, alarmId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_WAKE_CHECK)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle("Are you awake?")
            .setContentText("Tap \"I'm Awake\" within 60 seconds or the alarm rings again")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(pi)
            .setFullScreenIntent(pi, true)
            .build()
        try {
            manager(context).notify(ID_WAKE_CHECK, notification)
        } catch (e: SecurityException) {
            Log.w("Notifications", "POST_NOTIFICATIONS not granted", e)
        }
    }

    fun cancelWakeCheck(context: Context) = manager(context).cancel(ID_WAKE_CHECK)
}
