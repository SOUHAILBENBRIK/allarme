package com.allarme.app.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log

class MyDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        Log.i(TAG, "Device admin enabled")
        KioskManager.prepare(context)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Turning this off lets Allarme be uninstalled, so your alarms could be skipped."

    override fun onLockTaskModeEntering(context: Context, intent: Intent, pkg: String) {
        Log.i(TAG, "Lock task mode entered by $pkg")
    }

    override fun onLockTaskModeExiting(context: Context, intent: Intent) {
        Log.i(TAG, "Lock task mode exited")
    }

    companion object {
        private const val TAG = "DeviceAdmin"
        fun component(context: Context) = ComponentName(context, MyDeviceAdminReceiver::class.java)
    }
}
