package com.allarme.app.service

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.allarme.app.alarm.AlarmScheduler
import com.allarme.app.alarm.Notifications
import com.allarme.app.data.AlarmDatabase
import com.allarme.app.data.AlarmEntity
import com.allarme.app.ringing.AlarmRingingActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays the alarm on the alarm stream through Media3 ExoPlayer and, once a second, forces the alarm
 * stream back to maximum volume and pulses the vibrator, so volume keys, silent mode or a muted
 * stream cannot silence it. Only [stop] (called after the mission or snooze) ends it.
 */
class AlarmForegroundService : Service() {

    companion object {
        private const val TAG = "AlarmService"
        private const val WAKE_LOCK_TIMEOUT_MS = 60 * 60 * 1000L

        @Volatile
        var activeAlarmId: Long = -1L
            private set

        fun start(context: Context, alarmId: Long) {
            val intent = Intent(context, AlarmForegroundService::class.java)
                .putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            activeAlarmId = -1L // anti-escape stops immediately, not when onDestroy runs
            context.stopService(Intent(context, AlarmForegroundService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var audioManager: AudioManager
    private lateinit var vibrator: Vibrator

    private var player: ExoPlayer? = null
    private var toneGenerator: ToneGenerator? = null
    private var toneJob: Job? = null
    private var enforceJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var vibrateEnabled = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        }
        Notifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val requestedId = intent?.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L) ?: -1L

        if (!goForeground(requestedId)) {
            stopSelf()
            return START_NOT_STICKY
        }

        scope.launch {
            val dao = AlarmDatabase.get(applicationContext).alarmDao()
            val alarm = withContext(Dispatchers.IO) {
                if (requestedId > 0) dao.getById(requestedId) else dao.getRinging()
            }
            if (alarm == null || !alarm.isCurrentlyRinging) {
                Log.i(TAG, "Nothing is ringing, stopping")
                stopSelf()
                return@launch
            }
            if (activeAlarmId == alarm.id && (player != null || toneJob != null)) {
                launchRingingUi(alarm.id) // already ringing, just bring the screen back
                return@launch
            }
            beginRinging(alarm)
        }
        // If the system kills us, come back and look up the ringing alarm in Room.
        return START_STICKY
    }

    private fun goForeground(alarmId: Long): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            Notifications.ID_RINGING,
            Notifications.ringing(this, alarmId, null),
            type,
        )
        true
    } catch (e: Exception) {
        Log.e(TAG, "startForeground refused, retrying through an alarm-clock trampoline", e)
        val appContext = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val id = if (alarmId > 0) alarmId else AlarmDatabase.get(appContext).alarmDao().getRinging()?.id
            if (id != null) AlarmScheduler.scheduleResume(appContext, id, System.currentTimeMillis() + 1_000)
        }
        false
    }

    private fun beginRinging(alarm: AlarmEntity) {
        activeAlarmId = alarm.id
        vibrateEnabled = alarm.vibrate
        getSystemService(NotificationManager::class.java)
            .notify(Notifications.ID_RINGING, Notifications.ringing(this, alarm.id, alarm.label))
        acquireWakeLock()
        forceMaxAlarmVolume()
        startPlayback(alarm.ringtoneUri?.let(Uri::parse))
        startEnforcementLoop()
        launchRingingUi(alarm.id)
    }

    // ---------------------------------------------------------------- playback

    private fun startPlayback(customUri: Uri?) {
        val candidates = buildList {
            customUri?.let(::add)
            runCatching { RingtoneManager.getActualDefaultRingtoneUri(this@AlarmForegroundService, RingtoneManager.TYPE_ALARM) }
                .getOrNull()?.let(::add)
            add(Settings.System.DEFAULT_ALARM_ALERT_URI)
            add(Settings.System.DEFAULT_RINGTONE_URI)
        }.distinct()
        playCandidate(candidates, 0)
    }

    /** Tries each URI in turn (the chosen song may be unreadable before first unlock), then beeps. */
    private fun playCandidate(candidates: List<Uri>, index: Int) {
        releasePlayer()
        if (index >= candidates.size) {
            startToneFallback()
            return
        }
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_ALARM)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val exo = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(false)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        exo.repeatMode = Player.REPEAT_MODE_ONE
        exo.volume = 1f
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "Cannot play ${candidates[index]}, trying next source", error)
                mainHandler.post { playCandidate(candidates, index + 1) }
            }
        })
        exo.setMediaItem(MediaItem.fromUri(candidates[index]))
        exo.prepare()
        exo.playWhenReady = true
        player = exo
    }

    private fun startToneFallback() {
        toneJob?.cancel()
        toneJob = scope.launch {
            val generator = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, ToneGenerator.MAX_VOLUME) }
                .getOrNull() ?: return@launch
            toneGenerator = generator
            while (isActive) {
                generator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 900)
                delay(1_100)
            }
        }
    }

    private fun releasePlayer() {
        player?.release()
        player = null
    }

    // ---------------------------------------------------------------- un-mutable loop

    private fun startEnforcementLoop() {
        enforceJob?.cancel()
        enforceJob = scope.launch {
            var tick = 0
            while (isActive) {
                forceMaxAlarmVolume()
                player?.let { p ->
                    if (p.volume < 1f) p.volume = 1f
                    if (!p.playWhenReady) p.playWhenReady = true
                }
                if (vibrateEnabled) pulseVibration()
                // Anti-cheat: a short press on power turns the screen off; turn it back on at once.
                if (wakeScreenIfOff()) {
                    launchRingingUi(activeAlarmId)
                } else if (tick % 3 == 2 && !AlarmRingingActivity.isVisible && activeAlarmId > 0) {
                    // The ringing screen is not showing (home, recents, another app): put it back.
                    launchRingingUi(activeAlarmId)
                }
                tick++
                delay(1_000)
            }
        }
    }

    private fun forceMaxAlarmVolume() {
        try {
            val stream = AudioManager.STREAM_ALARM
            if (audioManager.isStreamMute(stream)) {
                audioManager.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
            }
            val max = audioManager.getStreamMaxVolume(stream)
            if (audioManager.getStreamVolume(stream) < max) {
                audioManager.setStreamVolume(stream, max, 0)
            }
        } catch (e: SecurityException) {
            // Total-silence DND without notification-policy access: the loop keeps retrying.
            Log.w(TAG, "Volume change refused", e)
        }
    }

    private fun pulseVibration() {
        if (!vibrator.hasVibrator()) return
        val effect = VibrationEffect.createOneShot(700, VibrationEffect.DEFAULT_AMPLITUDE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(
                effect,
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
    }

    private fun launchRingingUi(alarmId: Long) {
        try {
            startActivity(Notifications.ringingActivityIntent(this, alarmId))
        } catch (e: Exception) {
            Log.w(TAG, "Direct activity launch blocked, full-screen intent will show it", e)
        }
    }

    /** Returns true if the screen was off and has been switched back on. */
    private fun wakeScreenIfOff(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isInteractive) return false
        try {
            @Suppress("DEPRECATION")
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "allarme:screen",
            ).acquire(10_000)
        } catch (e: Exception) {
            Log.w(TAG, "Could not turn the screen back on", e)
        }
        return true
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "allarme:ringing")
            .apply { acquire(WAKE_LOCK_TIMEOUT_MS) }
    }

    override fun onDestroy() {
        scope.cancel()
        mainHandler.removeCallbacksAndMessages(null)
        releasePlayer()
        toneGenerator?.release()
        toneGenerator = null
        vibrator.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        activeAlarmId = -1L
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
