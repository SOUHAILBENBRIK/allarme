package com.allarme.app.settings

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

enum class ClockFormat(val label: String) { SYSTEM("System"), H12("12-hour"), H24("24-hour") }

enum class AccentColor(val label: String, val argb: Long) {
    SUNRISE("Sunrise", 0xFFFF7A45),
    EMBER("Ember", 0xFFFF4D4D),
    BLOSSOM("Blossom", 0xFFFF5C9A),
    LAVENDER("Lavender", 0xFF9C7BFF),
    OCEAN("Ocean", 0xFF4F8CFF),
    LAGOON("Lagoon", 0xFF26C6DA),
    FOREST("Forest", 0xFF3DBE7A),
    AMBER("Amber", 0xFFFFC107),
}

data class UiSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accent: AccentColor = AccentColor.SUNRISE,
    val dynamicColor: Boolean = false,
    val pureBlack: Boolean = false,
    val clockFormat: ClockFormat = ClockFormat.SYSTEM,
    val compactList: Boolean = false,
    val showSecondsOnRing: Boolean = false,
    val wakeCheckChime: Boolean = true,
    val wakeCheckVibration: Boolean = true,
) {
    fun is24Hour(context: Context): Boolean = when (clockFormat) {
        ClockFormat.SYSTEM -> DateFormat.is24HourFormat(context)
        ClockFormat.H12 -> false
        ClockFormat.H24 -> true
    }
}

/**
 * App-wide look & behaviour preferences. Stored in device-protected storage so the ringing and
 * wake-up-check screens can use the same theme before the phone is unlocked after a reboot.
 */
object AppSettings {
    private const val PREFS = "allarme_settings"

    @Volatile
    private var state: MutableStateFlow<UiSettings>? = null

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.createDeviceProtectedStorageContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun flow(context: Context): StateFlow<UiSettings> = stateFor(context).asStateFlow()

    fun current(context: Context): UiSettings = stateFor(context).value

    fun update(context: Context, transform: (UiSettings) -> UiSettings) {
        val flow = stateFor(context)
        val next = transform(flow.value)
        flow.value = next
        save(prefs(context), next)
    }

    fun reset(context: Context) = update(context) { UiSettings() }

    private fun stateFor(context: Context): MutableStateFlow<UiSettings> =
        state ?: synchronized(this) {
            state ?: MutableStateFlow(load(prefs(context))).also { state = it }
        }

    private fun load(p: SharedPreferences): UiSettings {
        val d = UiSettings()
        return UiSettings(
            themeMode = enumOrDefault(p.getString("themeMode", null), d.themeMode),
            accent = enumOrDefault(p.getString("accent", null), d.accent),
            dynamicColor = p.getBoolean("dynamicColor", d.dynamicColor),
            pureBlack = p.getBoolean("pureBlack", d.pureBlack),
            clockFormat = enumOrDefault(p.getString("clockFormat", null), d.clockFormat),
            compactList = p.getBoolean("compactList", d.compactList),
            showSecondsOnRing = p.getBoolean("showSecondsOnRing", d.showSecondsOnRing),
            wakeCheckChime = p.getBoolean("wakeCheckChime", d.wakeCheckChime),
            wakeCheckVibration = p.getBoolean("wakeCheckVibration", d.wakeCheckVibration),
        )
    }

    private fun save(p: SharedPreferences, s: UiSettings) {
        p.edit()
            .putString("themeMode", s.themeMode.name)
            .putString("accent", s.accent.name)
            .putBoolean("dynamicColor", s.dynamicColor)
            .putBoolean("pureBlack", s.pureBlack)
            .putString("clockFormat", s.clockFormat.name)
            .putBoolean("compactList", s.compactList)
            .putBoolean("showSecondsOnRing", s.showSecondsOnRing)
            .putBoolean("wakeCheckChime", s.wakeCheckChime)
            .putBoolean("wakeCheckVibration", s.wakeCheckVibration)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
}

/** "07:30" or "7:30 AM" depending on the clock-format setting. */
fun formatAlarmTime(hour: Int, minute: Int, is24Hour: Boolean): String =
    if (is24Hour) {
        "%02d:%02d".format(hour, minute)
    } else {
        val h = if (hour % 12 == 0) 12 else hour % 12
        "%d:%02d %s".format(h, minute, if (hour < 12) "AM" else "PM")
    }
