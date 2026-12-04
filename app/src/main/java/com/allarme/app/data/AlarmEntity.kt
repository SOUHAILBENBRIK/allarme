package com.allarme.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class MissionType(val displayName: String) {
    MATH("Math"),
    BARCODE("Barcode"),
    SHAKE("Shake"),
}

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int = 7,
    val minute: Int = 0,
    val label: String = "",
    val isEnabled: Boolean = true,
    /** Bitmask: bit 0 = Monday … bit 6 = Sunday. 0 means a one-shot alarm. */
    val repeatDays: Int = 0,

    // Sound
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null,
    val vibrate: Boolean = true,

    // Mission
    val missionType: MissionType = MissionType.MATH,
    val mathProblemCount: Int = 3,
    val shakeTarget: Int = 35,
    val barcodeValue: String? = null,

    // Snooze (single use per wake-up session, max 3 minutes)
    val snoozeEnabled: Boolean = true,
    val snoozeMinutes: Int = MAX_SNOOZE_MINUTES,
    val snoozeUsed: Boolean = false,
    val snoozeUntil: Long = 0,
    /** 2 after a snooze: doubles math problems / shakes on the next ring. */
    val difficultyMultiplier: Int = 1,

    // "Check if I woke up"
    val wakeUpCheckEnabled: Boolean = true,
    val wakeUpCheckDelayMinutes: Int = 7,
    /** When the pending wake-up check fires, 0 when none is pending. */
    val wakeUpCheckAt: Long = 0,
    /** When the visible 60 s countdown ends, 0 when no countdown is running. */
    val wakeUpDeadlineAt: Long = 0,

    // Watchdog
    val isCurrentlyRinging: Boolean = false,
    val nextTriggerAt: Long = 0,
) {
    val isRepeating: Boolean get() = repeatDays != 0

    fun repeatsOn(dayIndex: Int): Boolean = (repeatDays and (1 shl dayIndex)) != 0

    /** True while this alarm is part of an unfinished wake-up session. */
    val hasActiveSession: Boolean
        get() = isCurrentlyRinging || snoozeUntil > 0 || wakeUpCheckAt > 0

    companion object {
        const val MAX_SNOOZE_MINUTES = 3
        const val WAKE_CHECK_COUNTDOWN_SECONDS = 60
        const val EVERY_DAY = 0b1111111
        const val WEEKDAYS = 0b0011111
        const val WEEKENDS = 0b1100000
    }
}
