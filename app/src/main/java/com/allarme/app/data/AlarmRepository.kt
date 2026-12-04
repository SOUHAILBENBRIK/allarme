package com.allarme.app.data

import android.content.Context
import com.allarme.app.alarm.AlarmScheduler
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

    /** Refuses to delete an alarm whose wake-up session is still running (anti-cheat). */
    suspend fun delete(context: Context, alarm: AlarmEntity): Boolean {
        val dao = dao(context)
        val current = dao.getById(alarm.id) ?: return true
        if (current.hasActiveSession) return false
        AlarmScheduler.cancelAll(context, current.id)
        dao.delete(current)
        return true
    }

    suspend fun rescheduleAll(context: Context) {
        val dao = dao(context)
        dao.getEnabled().forEach { alarm ->
            dao.update(alarm.copy(nextTriggerAt = AlarmScheduler.schedule(context, alarm)))
        }
    }
}
