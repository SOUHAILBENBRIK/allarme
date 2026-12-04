package com.allarme.app.admin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Realme, OPPO, OnePlus, Xiaomi, Vivo, Huawei and others block apps from starting at boot unless
 * "Auto-launch" / "Autostart" is allowed. Without it the boot watchdog never runs, so powering
 * the phone off would silence the alarm. Android has no API to read this setting, so the user
 * confirms it by hand.
 */
object OemAutoStart {

    private val manufacturer = Build.MANUFACTURER.lowercase()

    /** True on brands known to block start-at-boot by default. */
    val isNeeded: Boolean
        get() = listOf("realme", "oppo", "oneplus", "xiaomi", "redmi", "poco", "vivo", "iqoo", "huawei", "honor", "asus", "letv", "meizu")
            .any { manufacturer.contains(it) }

    val hint: String
        get() = when {
            listOf("realme", "oppo", "oneplus").any { manufacturer.contains(it) } ->
                "App info → Battery usage → turn on \"Allow auto launch\" and \"Allow background activity\"."
            listOf("xiaomi", "redmi", "poco").any { manufacturer.contains(it) } ->
                "Security → Permissions → Autostart → turn on Allarme. Also set Battery saver to \"No restrictions\"."
            listOf("vivo", "iqoo").any { manufacturer.contains(it) } ->
                "i Manager → App manager → Autostart → turn on Allarme."
            listOf("huawei", "honor").any { manufacturer.contains(it) } ->
                "Phone Manager → App launch → Allarme → Manage manually, enable all three switches."
            else -> "Find \"Autostart\" or \"Auto launch\" for Allarme in your phone's settings and turn it on."
        }

    private val candidates = listOf(
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.oplus.safecenter", "com.oplus.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
        ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
    )

    /** Opens the brand's auto-launch screen, or this app's info page if none is found. */
    fun open(context: Context) {
        for (component in candidates) {
            val intent = Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
                // Not this brand or not this OS version: try the next one.
            }
        }
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private const val PREFS = "allarme_oem"
    private const val KEY_CONFIRMED = "autostart_confirmed"

    private fun prefs(context: Context) = context.applicationContext.createDeviceProtectedStorageContext()
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isConfirmed(context: Context): Boolean = prefs(context).getBoolean(KEY_CONFIRMED, false)

    fun setConfirmed(context: Context, confirmed: Boolean) =
        prefs(context).edit().putBoolean(KEY_CONFIRMED, confirmed).apply()
}
