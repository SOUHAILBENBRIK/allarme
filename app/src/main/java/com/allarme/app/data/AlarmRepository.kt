package com.allarme.app.data

import android.content.Context
import com.allarme.app.alarm.AlarmScheduler
import com.allarme.app.alarm.Notifications
import kotlinx.coroutines.flow.Flow

/** UI-facing operations that keep Room and AlarmManager in sync. */
object AlarmRepository {

    private fun dao(context: Context) = AlarmDatabase.get(context).alarmDao()

    fun observe(context: Context): Flow<List<AlarmEntity>> = dao(context).observeAll()

    suspend fun get(context: Context, id: Long): AlarmEntity? = dao(context).getById(id)

    /**
     * Saves user-editable fields. Runtime session fields (ringing, snooze, wake-up check) are
     * always taken from the database so an edit can never cancel a session in progress.
     */
    suspend fun save(context: Context, alarm: AlarmEntity): AlarmEntity {
        val dao = dao(context)
        val current = if (alarm.id > 0) dao.getById(alarm.id) else null
        val merged = if (current != null) {
            alarm.copy(
                isCurrentlyRinging = current.isCurrentlyRinging,
                snoozeUsed = current.snoozeUsed,
                snoozeUntil = current.snoozeUntil,
                difficultyMultiplier = current.difficultyMultiplier,
                wakeUpCheckAt = current.wakeUpCheckAt,
                wakeUpDeadlineAt = current.wakeUpDeadlineAt,
            )
        } else {
            alarm
        }
        val id = dao.upsert(merged)
        var saved = merged.copy(id = id)
        saved = if (saved.isEnabled) {
            saved.copy(nextTriggerAt = AlarmScheduler.schedule(context, saved))
        } else {
            AlarmScheduler.cancelMain(context, id)
            saved.copy(nextTriggerAt = 0)
        }
        dao.update(saved)
        return saved
    }

    suspend fun setEnabled(context: Context, alarm: AlarmEntity, enabled: Boolean): AlarmEntity =
        save(context, alarm.copy(isEnabled = enabled))

    /**
     * Deletes the alarm and everything scheduled for it (snooze, wake-up check). Only refused
     * while it is actually ringing — the ringing screen must be finished first.
     */
    suspend fun delete(context: Context, alarm: AlarmEntity): Boolean {
        val dao = dao(context)
        val current = dao.getById(alarm.id) ?: return true
        if (current.isCurrentlyRinging) return false
        AlarmScheduler.cancelAll(context, current.id)
        if (current.wakeUpCheckAt > 0) Notifications.cancelWakeCheck(context)
        dao.delete(current)
        return true
    }

    /** Puts a just-deleted alarm back (snackbar "Undo"), without its old session state. */
    suspend fun restore(context: Context, alarm: AlarmEntity): AlarmEntity =
        save(
            context,
            alarm.copy(
                isCurrentlyRinging = false,
                snoozeUsed = false,
                snoozeUntil = 0,
                difficultyMultiplier = 1,
                wakeUpCheckAt = 0,
                wakeUpDeadlineAt = 0,
            ),
        )

    suspend fun rescheduleAll(context: Context) {
        val dao = dao(context)
        dao.getEnabled().forEach { alarm ->
            dao.update(alarm.copy(nextTriggerAt = AlarmScheduler.schedule(context, alarm)))
        }
    }
}
