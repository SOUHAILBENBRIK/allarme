package com.allarme.app.admin

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.allarme.app.alarm.AlarmScheduler

/** Snapshot of every permission the alarm relies on, for normal (non-Device-Owner) users. */
data class ProtectionStatus(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val fullScreenIntent: Boolean,
    val overlay: Boolean,
    val batteryUnrestricted: Boolean,
    val camera: Boolean,
    val deviceAdmin: Boolean,
    val accessibility: Boolean,
    /** Brand "auto-launch" allowed (always true on phones that don't need it). */
    val autoStart: Boolean,
    val deviceOwner: Boolean,
) {
    /** Without these the alarm may not ring or show reliably. */
    val essentialsOk: Boolean
        get() = notifications && exactAlarms && fullScreenIntent && overlay && batteryUnrestricted

    private val all: List<Boolean>
        get() = listOf(
            notifications, exactAlarms, fullScreenIntent, overlay,
            batteryUnrestricted, camera, deviceAdmin, accessibility,
        ) + if (OemAutoStart.isNeeded) listOf(autoStart) else emptyList()

    val enabledCount: Int get() = all.count { it }
    val totalCount: Int get() = all.size

    companion object {
        fun read(context: Context): ProtectionStatus {
            val pkg = context.packageName
            return ProtectionStatus(
                notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    granted(context, Manifest.permission.POST_NOTIFICATIONS),
                exactAlarms = AlarmScheduler.canScheduleExact(context),
                fullScreenIntent = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                    context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent(),
                overlay = Settings.canDrawOverlays(context),
                batteryUnrestricted = context.getSystemService(PowerManager::class.java)
                    .isIgnoringBatteryOptimizations(pkg),
                camera = granted(context, Manifest.permission.CAMERA),
                deviceAdmin = context.getSystemService(DevicePolicyManager::class.java)
                    .isAdminActive(MyDeviceAdminReceiver.component(context)),
                accessibility = isAccessibilityEnabled(context),
                autoStart = !OemAutoStart.isNeeded || OemAutoStart.isConfirmed(context),
                deviceOwner = KioskManager.isDeviceOwner(context),
            )
        }

        private fun granted(context: Context, permission: String) =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

        fun isAccessibilityEnabled(context: Context): Boolean {
            val ours = ComponentName(context, AntiEscapeService::class.java)
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
        }
    }
}
