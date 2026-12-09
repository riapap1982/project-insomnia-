package app.projectinsomnia

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import kotlin.random.Random

/**
 * Plays the prepared word sounds through the night.
 * Runs as a foreground service with a light wake lock, so it keeps going
 * with the screen off and the phone locked. No internet involved.
 */
class SleepService : Service() {

    companion object {
        const val EXTRA_FILES = "files"
        const val EXTRA_DELAY_MIN = "delay"
        const val EXTRA_DURATION_MIN = "duration"
        const val EXTRA_VOLUME = "volume"
        const val EXTRA_WORDS = "words"
        const val ACTION_STOP = "app.projectinsomnia.STOP"
        private const val CHANNEL = "sleep"
        private const val NOTIF_ID = 7

        /** Pause between the two repeats of the same word. */
        private const val REPEAT_GAP_MS = 2_500L
        /** Random pause between different words. */
        private const val MIN_GAP_MS = 12_000L
        private const val MAX_GAP_MS = 28_000L

        /** True only while the service is alive in this process. */
        @Volatile var isRunning = false
            private set

        fun start(ctx: Context, files: List<String>, delayMin: Int, durationMin: Int, volume: Int, words: Int) {
            val i = Intent(ctx, SleepService::class.java)
                .putExtra(EXTRA_FILES, files.toTypedArray())
                .putExtra(EXTRA_DELAY_MIN, delayMin)
                .putExtra(EXTRA_DURATION_MIN, durationMin)
                .putExtra(EXTRA_VOLUME, volume)
                .putExtra(EXTRA_WORDS, words)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, SleepService::class.java).setAction(ACTION_STOP))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var files: List<String> = emptyList()
    private var volume = 0.3f
    private var words = 0
    private var endAt = 0L
    private var playing = false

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

        startInForeground(getString(R.string.notif_waiting, delayMin))
        isRunning = true
        Store(this).running = true

        val delayMs = delayMin * 60_000L
        val durationMs = durationMin * 60_000L
        endAt = System.currentTimeMillis() + delayMs + durationMs

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "insomnia:night").apply {
            acquire(delayMs + durationMs + 10 * 60_000L)
        }

        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            playing = true
            updateNotification(getString(R.string.notif_playing))
            playNext()
        }, delayMs)
        handler.postDelayed({ finish(completed = true) }, delayMs + durationMs)

        return START_NOT_STICKY
    }

    private fun playNext() {
        if (!playing || files.isEmpty()) return
        if (System.currentTimeMillis() >= endAt) { finish(true); return }
        val path = files[Random.nextInt(files.size)]
        playFile(path) {
            handler.postDelayed({
                playFile(path) {
                    handler.postDelayed({ playNext() }, Random.nextLong(MIN_GAP_MS, MAX_GAP_MS))
                }
            }, REPEAT_GAP_MS)
        }
    }

    private fun playFile(path: String, after: () -> Unit) {
        if (!playing) return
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

    private fun finish(completed: Boolean) {
        isRunning = false
        playing = false
        handler.removeCallbacksAndMessages(null)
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
        Store(this).running = false
        playing = false
        handler.removeCallbacksAndMessages(null)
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
            .addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, getString(R.string.stop), stop).build())
            .build()
    }

    private fun startInForeground(text: String) {
        val n = buildNotification(text)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }
}
