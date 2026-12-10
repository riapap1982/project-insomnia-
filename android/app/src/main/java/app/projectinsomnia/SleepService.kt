package app.projectinsomnia

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Plays the prepared word sounds through the night (TMR cues).
 *
 * Smart mode follows the sleep cycles: deep (slow-wave) sleep is strongest in
 * the first two ~90-minute cycles, so cues are only played inside two windows
 * after the start, and only while the phone feels the sleeper lying still.
 * Any movement silences the cues at once, so they never wake you.
 *
 * Manual mode simply waits [delay] minutes and then plays for [duration].
 *
 * Runs as a foreground service with a light wake lock, so it keeps going
 * with the screen off. No internet involved.
 */
class SleepService : Service(), SensorEventListener {

    companion object {
        const val EXTRA_FILES = "files"
        const val EXTRA_DELAY_MIN = "delay"
        const val EXTRA_DURATION_MIN = "duration"
        const val EXTRA_VOLUME = "volume"
        const val EXTRA_WORDS = "words"
        const val EXTRA_SMART = "smart"
        const val ACTION_STOP = "app.projectinsomnia.STOP"
        private const val CHANNEL = "sleep"
        private const val NOTIF_ID = 7

        /** Deep-sleep windows in smart mode, minutes after pressing Start. */
        val SMART_WINDOWS_MIN = listOf(35 to 75, 125 to 165)

        /** How long the sleeper must lie still before a cue may play. */
        private const val STILL_NEEDED_MS = 4 * 60_000L
        /** Linear acceleration (m/s²) that counts as a movement. */
        private const val MOVE_THRESHOLD = 0.35f

        /** Pause between the two repeats of the same word. */
        private const val REPEAT_GAP_MS = 2_500L
        /** Random pause between different words. */
        private const val MIN_GAP_MS = 12_000L
        private const val MAX_GAP_MS = 28_000L
        /** How often we look again when we are not allowed to play. */
        private const val CHECK_EVERY_MS = 15_000L

        /** True only while the service is alive in this process. */
        @Volatile var isRunning = false
            private set

        fun start(
            ctx: Context, files: List<String>, delayMin: Int, durationMin: Int,
            volume: Int, words: Int, smart: Boolean,
        ) {
            val i = Intent(ctx, SleepService::class.java)
                .putExtra(EXTRA_FILES, files.toTypedArray())
                .putExtra(EXTRA_DELAY_MIN, delayMin)
                .putExtra(EXTRA_DURATION_MIN, durationMin)
                .putExtra(EXTRA_VOLUME, volume)
                .putExtra(EXTRA_WORDS, words)
                .putExtra(EXTRA_SMART, smart)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, SleepService::class.java).setAction(ACTION_STOP))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var sensors: SensorManager? = null

    private var files: List<String> = emptyList()
    private var volume = 0.3f
    private var words = 0
    private var smart = true

    private var startedAt = 0L
    /** Play windows as absolute times [from, to). */
    private var windows: List<Pair<Long, Long>> = emptyList()
    private var active = false
    private var cuePlaying = false
    private var lastNotif = ""

    // movement detection
    private val gravity = FloatArray(3)
    private var gravityReady = false
    @Volatile private var lastMoveAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish(completed = false)
            return START_NOT_STICKY
        }
        files = intent?.getStringArrayExtra(EXTRA_FILES)?.toList().orEmpty()
        val delayMin = intent?.getIntExtra(EXTRA_DELAY_MIN, 30) ?: 30
        val durationMin = intent?.getIntExtra(EXTRA_DURATION_MIN, 180) ?: 180
        volume = (intent?.getIntExtra(EXTRA_VOLUME, 30) ?: 30) / 100f
        words = intent?.getIntExtra(EXTRA_WORDS, files.size) ?: files.size
        smart = intent?.getBooleanExtra(EXTRA_SMART, true) ?: true

        startedAt = System.currentTimeMillis()
        lastMoveAt = startedAt  // you are still getting settled when you press Start
        windows = if (smart) {
            SMART_WINDOWS_MIN.map { (a, b) -> startedAt + a * 60_000L to startedAt + b * 60_000L }
        } else {
            listOf(startedAt + delayMin * 60_000L to startedAt + (delayMin + durationMin) * 60_000L)
        }
        val endAt = windows.maxOf { it.second }

        startInForeground(getString(R.string.notif_waiting_sleep))
        isRunning = true
        active = true
        Store(this).running = true

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "insomnia:night").apply {
            acquire(endAt - startedAt + 10 * 60_000L)
        }

        if (smart) startMotionSensing()

        handler.removeCallbacksAndMessages(null)
        handler.post { tick() }
        return START_NOT_STICKY
    }

    // ---- scheduling ----

    private fun inWindow(now: Long) = windows.any { now >= it.first && now < it.second }
    private fun isStill(now: Long) = !smart || now - lastMoveAt >= STILL_NEEDED_MS

    private fun tick() {
        if (!active) return
        val now = System.currentTimeMillis()
        if (now >= windows.maxOf { it.second }) { finish(true); return }

        if (files.isNotEmpty() && inWindow(now) && isStill(now)) {
            notify(getString(R.string.notif_playing))
            playCue()
        } else {
            notify(getString(if (!inWindow(now)) R.string.notif_waiting_sleep else R.string.notif_waiting_still))
            handler.postDelayed({ tick() }, CHECK_EVERY_MS)
        }
    }

    /** One cue = the same word twice, softly, then a random pause. */
    private fun playCue() {
        val path = files[Random.nextInt(files.size)]
        cuePlaying = true
        playFile(path) {
            handler.postDelayed({
                if (!canStillPlay()) { endCue(); return@postDelayed }
                playFile(path) { endCue() }
            }, REPEAT_GAP_MS)
        }
    }

    private fun endCue() {
        if (!cuePlaying) return
        cuePlaying = false
        handler.postDelayed({ tick() }, Random.nextLong(MIN_GAP_MS, MAX_GAP_MS))
    }

    private fun canStillPlay(): Boolean {
        val now = System.currentTimeMillis()
        return active && inWindow(now) && isStill(now)
    }

    private fun playFile(path: String, after: () -> Unit) {
        if (!active) return
        releasePlayer()
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(path)
                setVolume(volume, volume)
                setOnCompletionListener { releasePlayer(); after() }
                setOnErrorListener { _, _, _ -> releasePlayer(); after(); true }
                prepare()
                start()
            }
        } catch (e: Exception) {
            releasePlayer()
            handler.postDelayed({ after() }, 1_000L)
        }
    }

    private fun releasePlayer() {
        player?.let { runCatching { it.release() } }
        player = null
    }

    // ---- movement (smart mode) ----

    private fun startMotionSensing() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        sensors = sm
        gravityReady = false
        sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_NORMAL, handler)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        if (!gravityReady) {
            gravity[0] = v[0]; gravity[1] = v[1]; gravity[2] = v[2]
            gravityReady = true
            return
        }
        // slow low-pass = gravity; what is left over = real movement
        val a = 0.9f
        for (i in 0..2) gravity[i] = a * gravity[i] + (1 - a) * v[i]
        val x = v[0] - gravity[0]
        val y = v[1] - gravity[1]
        val z = v[2] - gravity[2]
        if (sqrt(x * x + y * y + z * z) > MOVE_THRESHOLD) {
            lastMoveAt = System.currentTimeMillis()
            // moving now: stop any cue immediately so it can't wake you
            if (cuePlaying) {
                releasePlayer()
                cuePlaying = false
                handler.removeCallbacksAndMessages(null)
                handler.postDelayed({ tick() }, CHECK_EVERY_MS)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    // ---- end ----

    private fun finish(completed: Boolean) {
        isRunning = false
        active = false
        handler.removeCallbacksAndMessages(null)
        sensors?.unregisterListener(this)
        sensors = null
        releasePlayer()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        val store = Store(this)
        store.running = false
        if (completed && words > 0) store.pendingCheckWords = words
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else @Suppress("DEPRECATION") stopForeground(true)
        stopSelf()
    }

    override fun onDestroy() {
        isRunning = false
        active = false
        Store(this).running = false
        handler.removeCallbacksAndMessages(null)
        sensors?.unregisterListener(this)
        releasePlayer()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    // ---- notification ----

    private fun buildNotification(text: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        val stop = PendingIntent.getService(this, 1, Intent(this, SleepService::class.java).setAction(ACTION_STOP), flags)

        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL) else @Suppress("DEPRECATION") Notification.Builder(this)
        return b.setSmallIcon(R.drawable.ic_moon)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, getString(R.string.stop), stop).build())
            .build()
    }

    private fun startInForeground(text: String) {
        lastNotif = text
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun notify(text: String) {
        if (text == lastNotif) return
        lastNotif = text
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }
}
