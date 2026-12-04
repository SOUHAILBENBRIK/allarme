package com.allarme.app.alarm

import android.content.Context
import android.util.Log
import com.allarme.app.admin.KioskManager
import com.allarme.app.data.AlarmDatabase
import com.allarme.app.data.AlarmEntity
import com.allarme.app.service.AlarmForegroundService
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The wake-up session state machine. All transitions are serialized by one mutex and persisted to
 * Room before anything else happens, so a forced reboot at any point resumes the right state.
 *
 *   scheduled ──fire──▶ RINGING ──mission done──▶ WAKE-CHECK PENDING ──"I'm awake"──▶ done
 *                        │  ▲                              │
 *                 snooze │  └──────── 60 s timeout ────────┘
 *                        ▼
 *                     SNOOZED ──3 min──▶ RINGING (difficulty ×2)
 */
object AlarmController {
    private const val TAG = "AlarmController"
    private val mutex = Mutex()

    private fun dao(context: Context) = AlarmDatabase.get(context).alarmDao()

    /** Handles ACTION_FIRE / SNOOZE / RESUME / TEST. */
    suspend fun handleTrigger(context: Context, alarmId: Long, action: String) {
        val shouldRing = mutex.withLock {
            val dao = dao(context)
            val alarm = dao.getById(alarmId) ?: return@withLock false
            var updated = alarm

            if (action == AlarmScheduler.ACTION_FIRE) {
                // Arm the next occurrence first so it can never be lost.
                updated = if (alarm.isRepeating) {
                    alarm.copy(nextTriggerAt = AlarmScheduler.schedule(context, alarm))
                } else {
                    alarm.copy(isEnabled = false, nextTriggerAt = 0)
                }
                // A regular fire starts a brand-new wake-up session.
                if (!alarm.isCurrentlyRinging) {
                    AlarmScheduler.cancelWakeUpDeadline(context, alarm.id)
                    updated = updated.copy(
                        snoozeUsed = false,
                        snoozeUntil = 0,
                        difficultyMultiplier = 1,
                        wakeUpCheckAt = 0,
                        wakeUpDeadlineAt = 0,
                    )
                }
            }

            if (action == AlarmScheduler.ACTION_RESUME && !alarm.isCurrentlyRinging) {
                dao.update(updated)
                return@withLock false
            }

            val other = dao.getRinging()
            if (other != null && other.id != alarm.id) {
                Log.w(TAG, "Alarm ${other.id} is already ringing; alarm ${alarm.id} skipped")
                dao.update(updated)
                return@withLock false
            }

            dao.update(updated.copy(isCurrentlyRinging = true, snoozeUntil = 0))
            true
        }
        if (shouldRing) startRinging(context, alarmId)
    }

    private fun startRinging(context: Context, alarmId: Long) {
        KioskManager.setRingingRestrictions(context, true)
        AlarmForegroundService.start(context, alarmId)
    }

    /** Mission solved: stop ringing and arm the "Check if I woke up" alarm. */
    suspend fun onMissionCompleted(context: Context, alarmId: Long) {
        mutex.withLock {
            val dao = dao(context)
            val alarm = dao.getById(alarmId) ?: return@withLock
            if (alarm.wakeUpCheckEnabled) {
                val at = System.currentTimeMillis() + alarm.wakeUpCheckDelayMinutes * 60_000L
                dao.update(alarm.copy(isCurrentlyRinging = false, wakeUpCheckAt = at, wakeUpDeadlineAt = 0))
                AlarmScheduler.scheduleWakeUpCheck(context, alarm.id, at)
            } else {
                dao.update(endSession(alarm))
            }
        }
        AlarmForegroundService.stop(context)
        KioskManager.setRingingRestrictions(context, false)
    }

    /** Single-use snooze, max 3 minutes; doubles the mission on the next ring. */
    suspend fun snooze(context: Context, alarmId: Long): Boolean {
        val snoozed = mutex.withLock {
            val dao = dao(context)
            val alarm = dao.getById(alarmId) ?: return@withLock false
            if (!alarm.snoozeEnabled || alarm.snoozeUsed || !alarm.isCurrentlyRinging) return@withLock false
            val minutes = alarm.snoozeMinutes.coerceIn(1, AlarmEntity.MAX_SNOOZE_MINUTES)
            val until = System.currentTimeMillis() + minutes * 60_000L
            dao.update(
                alarm.copy(
                    isCurrentlyRinging = false,
                    snoozeUsed = true,
                    snoozeUntil = until,
                    difficultyMultiplier = 2,
                ),
            )
            AlarmScheduler.scheduleSnooze(context, alarm.id, until)
            true
        }
        if (snoozed) {
            AlarmForegroundService.stop(context)
            KioskManager.setRingingRestrictions(context, false)
        }
        return snoozed
    }

    /** The wake-up check screen is due: start the 60 s deadline. Returns it, or null if not pending. */
    suspend fun onWakeUpCheckShown(context: Context, alarmId: Long): Long? = mutex.withLock {
        val dao = dao(context)
        val alarm = dao.getById(alarmId) ?: return@withLock null
        if (alarm.wakeUpCheckAt == 0L || alarm.isCurrentlyRinging) return@withLock null
        val deadline = System.currentTimeMillis() + AlarmEntity.WAKE_CHECK_COUNTDOWN_SECONDS * 1_000L
        dao.update(alarm.copy(wakeUpDeadlineAt = deadline))
        // Exact backup in case the check screen is killed or never shown.
        AlarmScheduler.scheduleWakeUpDeadline(context, alarm.id, deadline + 1_500)
        deadline
    }

    suspend fun onWakeUpConfirmed(context: Context, alarmId: Long) {
        mutex.withLock {
            val dao = dao(context)
            val alarm = dao.getById(alarmId) ?: return@withLock
            dao.update(endSession(alarm))
        }
        AlarmScheduler.cancelWakeUpDeadline(context, alarmId)
        Notifications.cancelWakeCheck(context)
    }

    /** Countdown hit 0: assume I fell back asleep and ring again. Idempotent. */
    suspend fun onWakeUpCheckFailed(context: Context, alarmId: Long): Boolean {
        val failed = mutex.withLock {
            val dao = dao(context)
            val alarm = dao.getById(alarmId) ?: return@withLock false
            if (alarm.wakeUpCheckAt == 0L || alarm.isCurrentlyRinging) return@withLock false
            dao.update(
                alarm.copy(
                    wakeUpCheckAt = 0,
                    wakeUpDeadlineAt = 0,
                    isCurrentlyRinging = true,
                    snoozeUsed = true, // no snooze after falling back asleep
                ),
            )
            true
        }
        if (failed) {
            Log.i(TAG, "Wake-up check failed for alarm $alarmId, ringing again")
            AlarmScheduler.cancelWakeUpDeadline(context, alarmId)
            Notifications.cancelWakeCheck(context)
            startRinging(context, alarmId)
        }
        return failed
    }

    private fun endSession(alarm: AlarmEntity) = alarm.copy(
        isCurrentlyRinging = false,
        snoozeUsed = false,
        snoozeUntil = 0,
        difficultyMultiplier = 1,
        wakeUpCheckAt = 0,
        wakeUpDeadlineAt = 0,
    )
}
