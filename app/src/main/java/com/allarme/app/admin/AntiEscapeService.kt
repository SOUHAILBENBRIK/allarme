package com.allarme.app.admin

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.allarme.app.alarm.Notifications
import com.allarme.app.service.AlarmForegroundService

/**
 * Anti-escape for normal users (no Device Owner needed).
 *
 * Does nothing unless an alarm is ringing. While one is, any window that is not Allarme (power
 * menu, notification shade, launcher, recents, Settings, another app) is closed and the ringing
 * screen is brought back. Phone calls and the keyboard are left alone.
 * It never reads window content (canRetrieveWindowContent = false).
 */
class AntiEscapeService : AccessibilityService() {

    private var lastActionAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val alarmId = AlarmForegroundService.activeAlarmId
        if (alarmId <= 0) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg in allowedPackages()) return

        val now = SystemClock.uptimeMillis()
        if (now - lastActionAt < DEBOUNCE_MS) return
        lastActionAt = now

        // Close whatever opened: power menu (SystemUI, "android", or an OEM package such as
        // com.oplus.* / com.coloros.* / com.miui.*), notification shade, quick settings, recents.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
        performGlobalAction(GLOBAL_ACTION_BACK)
        Log.i(TAG, "Blocked window from $pkg (${event.className}) while ringing")
        try {
            startActivity(Notifications.ringingActivityIntent(this, alarmId))
        } catch (e: Exception) {
            Log.w(TAG, "Could not bring the ringing screen back", e)
        }
    }

    override fun onInterrupt() = Unit

    private fun allowedPackages(): Set<String> = buildSet {
        add("com.android.server.telecom")
        add("com.android.incallui")
        getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add)
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
            ?.let(::add)
    }

    private companion object {
        const val TAG = "AntiEscapeService"
        const val DEBOUNCE_MS = 250L
    }
}
