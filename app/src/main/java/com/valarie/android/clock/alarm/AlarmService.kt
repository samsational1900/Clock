package com.valarie.android.clock.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import com.valarie.android.clock.R
import com.valarie.android.clock.data.ClockStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The ringer.
 *
 * ## Why this one *is* a foreground service
 *
 * Unlike the timer and stopwatch notifications, which are a timestamp the platform renders, a
 * ringing alarm is genuine ongoing work: a looping `MediaPlayer` and a repeating vibration that
 * must keep running with the screen off and the app long since swapped out. That is what a
 * foreground service is for. It is started from an exact alarm's broadcast, which grants the
 * temporary allowlist that makes a background start legal.
 *
 * The declared type is `mediaPlayback`, an honest description of what it does; there is no
 * alarm-specific type in the enum.
 *
 * ## Audio
 *
 * `USAGE_ALARM` is the whole ballgame. It routes to the alarm stream, so the alarm sounds at alarm
 * volume rather than media volume, it survives Do Not Disturb, and it keeps playing when the user
 * is on a call. `setLooping` because an alarm that plays a four-second ringtone once is not one.
 *
 * ## Giving up
 *
 * [com.valarie.android.clock.data.AlarmSettings.silenceAfterMinutes] is enforced here rather than by the
 * UI, because by then there may be no UI. When it expires the service stops itself, which is also
 * what makes the notification disappear.
 */
class AlarmService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var silenceJob: Job? = null
    private var volumeRampJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Notifications.ensureChannels(this)
        val safeIntent = intent ?: run {
            stopSelf()
            return START_NOT_STICKY
        }
        when (safeIntent.action) {
            ACTION_START -> startRinging(safeIntent.getLongExtra(AlarmReceiver.EXTRA_ID, -1L))
            ACTION_START_TIMER -> startTimerChime()
            else -> stopSelf()
        }
        // Not sticky: a restarted ringer with no intent has no idea which alarm it is, and an
        // alarm that resurrects itself after the user killed the app is a bug report.
        return START_NOT_STICKY
    }

    private fun startRinging(id: Long) {
        scope.launch {
            val store = ClockStore(this@AlarmService)
            val alarm = store.alarmsNow().firstOrNull { it.id == id }
            val settings = store.settingsNow()
            val label = alarm?.label?.ifBlank { null } ?: "Alarm"

            foreground(ringingNotification(this@AlarmService, id, label))
            play(
                uri = alarm?.soundUri?.let(Uri::parse) ?: defaultAlarmUri(),
                gradualSeconds = settings.alarms.graduallyIncreaseVolumeSeconds,
            )
            if (alarm?.vibrate != false) vibrate(ALARM_PATTERN)

            runCatching {
                val ringIntent = Intent(this@AlarmService, AlarmRingActivity::class.java).apply {
                    putExtra(AlarmReceiver.EXTRA_ID, id)
                    putExtra(AlarmRingActivity.EXTRA_LABEL, label)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(ringIntent)
            }

            silenceJob = launch {
                // 0 is "Never". Multiplying it out would `delay(0)` and stop the service on the
                // next dispatch, so the alarm would silence itself the instant it started ringing.
                val minutes = settings.alarms.silenceAfterMinutes
                if (minutes <= 0) return@launch
                delay(minutes * 60_000L)
                val latest = store.alarmsNow()
                val target = latest.firstOrNull { it.id == id }
                if (target != null && target.deleteAfterFiring && target.snoozedUntilMillis == null) {
                    AlarmScheduler.cancel(this@AlarmService, id)
                    store.putAlarms(latest.filterNot { it.id == id })
                }
                stopSelf()
            }
        }
    }

    private fun startTimerChime() {
        scope.launch {
            val settings = ClockStore(this@AlarmService).settingsNow()
            foreground(timerNotification(this@AlarmService))
            play(
                uri = settings.timers.soundUri?.let(Uri::parse) ?: defaultAlarmUri(),
                gradualSeconds = settings.timers.graduallyIncreaseVolumeSeconds,
            )
            if (settings.timers.vibrate) vibrate(TIMER_PATTERN)
            silenceJob = launch {
                val minutes = settings.alarms.silenceAfterMinutes
                if (minutes <= 0) return@launch
                delay(minutes * 60_000L)
                stopSelf()
            }
        }
    }

    private fun foreground(n: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(Notifications.ID_RINGING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(Notifications.ID_RINGING, n)
        }
    }

    private fun play(uri: Uri, gradualSeconds: Int = 0) {
        // "silent" is a deliberate choice, not a broken URI to fall back from.
        if (uri.toString() == com.valarie.android.clock.ui.sheets.SILENT) return
        val startVol = if (gradualSeconds > 0) 0.05f else 1f
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                setDataSource(this@AlarmService, uri)
                isLooping = true
                setVolume(startVol, startVol)
                prepare()
                start()
            }
        }.onFailure {
            // A ringtone the user picked can be deleted, or live on an unmounted SD card. Silence
            // is not an acceptable alarm, so fall back rather than let the exception kill it.
            runCatching {
                player = MediaPlayer.create(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
                    ?.apply {
                        isLooping = true
                        setVolume(startVol, startVol)
                        start()
                    }
            }
        }
        volumeRampJob?.cancel()
        if (gradualSeconds > 0 && player != null) {
            volumeRampJob = scope.launch {
                val steps = gradualSeconds * 4
                val stepDelay = 250L
                for (i in 1..steps) {
                    delay(stepDelay)
                    val fraction = i.toFloat() / steps.toFloat()
                    val v = (0.05f + 0.95f * fraction).coerceIn(0.05f, 1f)
                    runCatching { player?.setVolume(v, v) }
                }
            }
        }
    }

    private fun vibrate(pattern: LongArray) {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService<VibratorManager>()?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService<Vibrator>()
        }
        // Index 0 restarts the pattern from its first element, i.e. repeat forever.
        val effect = VibrationEffect.createWaveform(pattern, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator?.vibrate(effect, attrs)
        } else {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator?.vibrate(effect, attrs)
        }
    }

    override fun onDestroy() {
        silenceJob?.cancel()
        volumeRampJob?.cancel()
        runCatching { player?.stop() }
        player?.release()
        player = null
        vibrator?.cancel()
        scope.cancel()
        NotificationManagerCompat.from(this).cancel(Notifications.ID_RINGING)
        super.onDestroy()
    }

    private fun defaultAlarmUri(): Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

    companion object {
        const val ACTION_START = "com.valarie.android.clock.RING"
        const val ACTION_START_TIMER = "com.valarie.android.clock.RING_TIMER"

        /** Half a second on, half off: insistent without being a klaxon. */
        private val ALARM_PATTERN = longArrayOf(0, 500, 500)
        private val TIMER_PATTERN = longArrayOf(0, 300, 200, 300, 900)

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }

        private fun ringingNotification(context: Context, id: Long, label: String) =
            NotificationCompat.Builder(context, Notifications.CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(label)
                .setContentText("Alarm")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                // The full-screen intent is what wakes the device and puts the dismiss screen in
                // front of a locked phone. It degrades to a heads-up banner where the permission
                // is not held. That is still usable, since both actions are on the notification.
                .setFullScreenIntent(AlarmRingActivity.intent(context, id, label), true)
                .setContentIntent(AlarmRingActivity.intent(context, id, label))
                .addAction(0, "Snooze", Notifications.broadcast(context, ClockActionReceiver.ACTION_SNOOZE, 10, id))
                .addAction(0, "Dismiss", Notifications.broadcast(context, ClockActionReceiver.ACTION_DISMISS, 11, id))
                .build()

        private fun timerNotification(context: Context) =
            NotificationCompat.Builder(context, Notifications.CHANNEL_ALARM)
                .setSmallIcon(R.drawable.ic_stat_timer)
                .setContentTitle("Timer")
                .setContentText("Time's up")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setContentIntent(Notifications.openApp(context, Notifications.TAB_TIMERS))
                .addAction(0, "Stop", Notifications.broadcast(context, ClockActionReceiver.ACTION_TIMER_CANCEL, 24))
                .build()
    }
}
