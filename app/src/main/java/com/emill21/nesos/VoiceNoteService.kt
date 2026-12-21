package com.emill21.nesos

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.io.File

/**
 * Records a voice note. Android only lets an app keep using the microphone in the background
 * while it shows a notification, so this runs as a small foreground service. The island shows
 * a red recording pill; tap it to stop and save.
 */
class VoiceNoteService : Service() {

    companion object {
        private const val ACTION_START = "com.emill21.nesos.voice.START"
        private const val ACTION_STOP = "com.emill21.nesos.voice.STOP"
        private const val CHANNEL = "voice_notes"
        private const val ID = 7
        /** Recordings stop on their own after this long. */
        private const val MAX_MS = 10 * 60_000L

        @Volatile
        private var instance: VoiceNoteService? = null

        /** Typed text to save together with the recording, set by the note box. */
        @Volatile
        var pendingText: String = ""

        /** Wall-clock time the current recording started, or 0 when not recording. */
        fun recordingSince(): Long = instance?.since ?: 0L

        fun start(c: Context) {
            ContextCompat.startForegroundService(c, Intent(c, VoiceNoteService::class.java).setAction(ACTION_START))
        }

        /** Stops and saves the recording. Safe to call from the island (same app). */
        fun stopNow() {
            instance?.finishRecording(save = true)
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var since = 0L
    private var startedUptime = 0L
    private val autoStop = Runnable { finishRecording(save = true) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> finishRecording(save = true)
            else -> begin()
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm?.getNotificationChannel(CHANNEL) == null) {
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Voice notes", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while Nesos records a voice note"
                }
            )
        }
        val stop = PendingIntent.getService(
            this, 1, Intent(this, VoiceNoteService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Recording a voice note")
            .setContentText("Tap the island or Stop to save it")
            .setOngoing(true)
            .setUsesChronometer(true)
            .setWhen(System.currentTimeMillis())
            .addAction(Notification.Action.Builder(null, "Stop and save", stop).build())
            .build()
    }

    private fun begin() {
        if (recorder != null) return
        try {
            ServiceCompat.startForeground(
                this, ID, notification(),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        } catch (_: Exception) {
            stopSelf()
            return
        }
        val out = File(NotesStore.voiceDir(this), "voice_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(out.absolutePath)
            r.prepare()
            r.start()
        } catch (_: Exception) {
            runCatching { r.release() }
            out.delete()
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        recorder = r
        file = out
        since = System.currentTimeMillis()
        startedUptime = SystemClock.elapsedRealtime()
        instance = this
        main.postDelayed(autoStop, MAX_MS)
        IslandService.instance?.voiceStarted(since)
    }

    fun finishRecording(save: Boolean) {
        main.removeCallbacks(autoStop)
        val r = recorder
        val f = file
        val duration = SystemClock.elapsedRealtime() - startedUptime
        recorder = null
        file = null
        since = 0L
        instance = null
        var saved = false
        if (r != null) {
            val ok = try {
                r.stop()
                true
            } catch (_: Exception) {
                false // stopped too soon: nothing usable was recorded
            }
            runCatching { r.release() }
            if (save && ok && f != null && f.length() > 0 && duration > 600) {
                NotesStore.add(
                    this,
                    Note(
                        id = System.currentTimeMillis(), created = System.currentTimeMillis(),
                        text = pendingText.trim(), audio = f.name, durationMs = duration,
                    )
                )
                saved = true
            } else {
                f?.delete()
            }
        }
        pendingText = ""
        IslandService.instance?.voiceStopped(saved)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (recorder != null) finishRecording(save = true)
        super.onDestroy()
    }
}
