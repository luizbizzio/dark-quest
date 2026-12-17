package com.luizbizzio.darkquest

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.text.format.DateFormat
import java.util.Date

/** One-shot display power request. Never reasserts OFF after the user wakes the headset. */
class AudioSessionService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var foreground = false
    private var registered = false
    private var screenOffSent = false
    private var sawLock = false
    private var ending = false
    private var generation = 0
    private val pm get() = getSystemService(PowerManager::class.java)
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!running) return
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> sawLock = true
                Intent.ACTION_SCREEN_ON -> if (sawLock && screenOffSent) finish(false)
            }
        }
    }
    private val poll = object : Runnable {
        override fun run() {
            if (!running || ending) return
            if (screenOffSent) {
                if (!pm.isInteractive) sawLock = true
                else if (sawLock) { finish(false); return }
            }
            handler.postDelayed(this, 1000L)
        }
    }
    private val limit = Runnable { finish(true) }
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Language.wrap(base))
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            if (running) finish(!waiting) else stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        if (intent?.action != ACTION_START) { stopSelf(); return START_NOT_STICKY }
        try {
            startNotification(); foreground = true
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, packageName + ":audio-only").apply {
                setReferenceCounted(false); acquire(MAX_SESSION + 120_000L)
            }
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
            registered = true
            running = true; ending = false; sawLock = false; screenOffSent = false
            lastError = null
            val epoch = ++generation
            SessionLog.add(this, "Display-off requested.")
            val minutes = DisplayDelay.minutes(this)
            if (minutes > 0) {
                // Delay mode: audio and screens stay as they are until the chosen time, then the displays turn off.
                stopsAt = System.currentTimeMillis() + minutes * 60_000L; waiting = true
                showForeground()
                SessionLog.add(this, "Display-off scheduled in $minutes min.")
                handler.postDelayed({
                    if (epoch != generation || !running || ending) return@postDelayed
                    waiting = false; stopsAt = 0L; showForeground()
                    if (!pm.isInteractive) { SessionLog.add(this, "Headset already asleep at the scheduled time."); finish(false) }
                    else { sawLock = false; turnOff(epoch) }
                }, minutes * 60_000L)
            } else turnOff(epoch)
        } catch (e: Exception) {
            lastError = e.message ?: getString(R.string.start_failed)
            SessionLog.add(this, "Session start failed: ${e.javaClass.simpleName}")
            cleanup(); stopSelf()
        }
        return START_NOT_STICKY
    }
    /** Sends the display-off request over the local ADB shell and arms the wake/lock watchers. */
    private fun turnOff(epoch: Int) {
        LocalAdb.worker.execute {
            var adb: LocalAdb? = null
            var reachedDisplay = false
            val failure = try {
                adb = LocalAdb.get(this)
                adb.connectAuto(this)
                if (!pm.isInteractive) error(getString(R.string.err_locked))
                Progress.phase = R.string.phase_display_off
                reachedDisplay = true
                adb.screenOff(this)
                null
            } catch (e: Exception) {
                SessionLog.add(this, "Display-off failed: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(160)}")
                e.message ?: getString(R.string.err_display_off)
            }
            finally { runCatching { adb?.disconnect() }; Progress.phase = 0 }
            handler.post {
                if (epoch != generation || !running || ending) return@post
                if (failure != null) {
                    lastError = failure.take(180)
                    // Only try to restore if the display command may have run.
                    finish(reachedDisplay)
                } else {
                    SessionLog.add(this, "Displays off.")
                    screenOffSent = true
                    activeSince = SystemClock.elapsedRealtime()
                    if (sawLock && pm.isInteractive) finish(false)
                    else { handler.post(poll); handler.postDelayed(limit, MAX_SESSION) }
                }
            }
        }
    }
    private fun startNotification() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("audio_only", getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        showForeground()
    }
    private fun showForeground() {
        val note = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIFICATION, note)
    }
    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 2, Intent(this, AudioSessionService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = if (waiting) timerText(this) else getString(R.string.notif_text)
        return Notification.Builder(this, "audio_only").setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name)).setContentText(text)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.action_on), stop).build()).build()
    }
    private fun finish(restore: Boolean) {
        if (ending || !running) return
        ending = true
        handler.removeCallbacks(poll); handler.removeCallbacks(limit)
        if (!restore) { SessionLog.add(this, "Session ended."); cleanup(); stopSelf(); return }
        // Explicit stop or safety limit: serialize restoration after any in-flight OFF request.
        LocalAdb.worker.execute {
            var adb: LocalAdb? = null
            try {
                adb = LocalAdb.get(this)
                adb.connectAuto(this)
                Progress.phase = R.string.phase_display_on
                val result = adb.restore(this)
                check(result.lineSequence().any { it.trim() == "RESTORE_REQUEST_OK" })
                SessionLog.add(this, "Displays restored.")
            } catch (e: Exception) {
                SessionLog.add(this, "Restore failed: ${e.javaClass.simpleName}: ${e.message.orEmpty().take(160)}")
                if (lastError == null) lastError = getString(R.string.err_restore_hint)
            } finally { runCatching { adb?.disconnect() }; Progress.phase = 0 }
            handler.post { cleanup(); stopSelf() }
        }
    }
    private fun cleanup() {
        generation++
        handler.removeCallbacksAndMessages(null)
        if (registered) { runCatching { unregisterReceiver(receiver) }; registered = false }
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }; wakeLock = null
        running = false; activeSince = 0L; stopsAt = 0L; waiting = false
        if (foreground) { stopForeground(STOP_FOREGROUND_REMOVE); foreground = false }
    }
    override fun onDestroy() { cleanup(); super.onDestroy() }
    companion object {
        const val ACTION_START = "com.luizbizzio.darkquest.START"
        const val ACTION_STOP = "com.luizbizzio.darkquest.STOP"
        private const val MAX_SESSION = 8 * 60 * 60 * 1000L
        private const val NOTIFICATION = 23
        @Volatile var running = false
            private set
        @Volatile var activeSince = 0L
            private set
        @Volatile var lastError: String? = null
            private set
        /** Wall-clock time the displays turn off while the delay runs, else 0. */
        @Volatile var stopsAt = 0L
            private set
        /** True while the delay runs: displays still on, audio untouched. */
        @Volatile var waiting = false
            private set
        fun timerText(c: Context): String = c.getString(R.string.timer_active, DateFormat.getTimeFormat(c).format(Date(stopsAt)))
        /** Forget the last failure once a connection works again. */
        fun clearError() { lastError = null }
    }
}
