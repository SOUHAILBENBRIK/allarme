package com.allarme.app.admin

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.os.UserManager
import android.util.Log

/** Device Owner + Lock Task Mode helpers. Every call is a safe no-op when not Device Owner. */
object KioskManager {
    private const val TAG = "KioskManager"

    private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    fun isDeviceOwner(context: Context): Boolean = dpm(context).isDeviceOwnerApp(context.packageName)

    /** Whitelists this package for Lock Task and disables status bar, home, recents and power menu. */
    fun prepare(context: Context): Boolean {
        if (!isDeviceOwner(context)) return false
        val dpm = dpm(context)
        val admin = MyDeviceAdminReceiver.component(context)
        return try {
            dpm.setLockTaskPackages(admin, arrayOf(context.packageName))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
            }
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Could not configure lock task", e)
            false
        }
    }

    fun isInLockTask(context: Context): Boolean =
        context.getSystemService(ActivityManager::class.java).lockTaskModeState !=
            ActivityManager.LOCK_TASK_MODE_NONE

    fun enterLockTask(activity: Activity): Boolean {
        if (!prepare(activity)) return false
        if (isInLockTask(activity)) return true
        if (!dpm(activity).isLockTaskPermitted(activity.packageName)) return false
        return try {
            activity.startLockTask()
            true
        } catch (e: Exception) {
            Log.e(TAG, "startLockTask failed", e)
            false
        }
    }

    fun exitLockTask(activity: Activity) {
        if (!isInLockTask(activity)) return
        try {
            activity.stopLockTask()
        } catch (e: Exception) {
            Log.e(TAG, "stopLockTask failed", e)
        }
    }

    /** While ringing, block Safe Mode boot (it would disable this app and kill the watchdog). */
    fun setRingingRestrictions(context: Context, ringing: Boolean) {
        if (!isDeviceOwner(context)) return
        val admin = MyDeviceAdminReceiver.component(context)
        try {
            if (ringing) {
                dpm(context).addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            } else {
                dpm(context).clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Could not change safe boot restriction", e)
        }
    }

    /** Developer escape hatch: drop Device Owner so the app can be uninstalled. */
    @Suppress("DEPRECATION")
    fun releaseDeviceOwner(context: Context): Boolean {
        if (!isDeviceOwner(context)) return false
        val dpm = dpm(context)
        val admin = MyDeviceAdminReceiver.component(context)
        return try {
            dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT)
            dpm.setLockTaskPackages(admin, emptyArray())
            dpm.clearDeviceOwnerApp(context.packageName)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "clearDeviceOwnerApp failed", e)
            false
        }
    }
}
