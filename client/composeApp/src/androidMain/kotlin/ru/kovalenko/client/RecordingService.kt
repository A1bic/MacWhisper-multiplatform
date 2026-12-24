package ru.kovalenko.client

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import java.io.File
import ru.kovalenko.client.data.PickedFile

class RecordingService : Service() {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    companion object {
        private const val ACTION_START = "start"
        private const val ACTION_STOP = "stop"
        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1

        @Volatile
        var isRecording = false
            private set

        @Volatile
        var onFinished: ((PickedFile?) -> Unit)? = null

        fun start(context: Context) {
            val intent = Intent(context, RecordingService::class.java).apply { action = ACTION_START }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RecordingService::class.java).apply { action = ACTION_STOP })
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_STOP -> stopRecording()
        }
        return START_NOT_STICKY
    }

    private fun startRecording() {
        if (isRecording) return
        createChannel()
        startForegroundCompat()
        val file = File(cacheDir, "rec_${System.currentTimeMillis()}.m4a")
        val r =
            MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        recorder = r
        outputFile = file
        isRecording = true
    }

    private fun stopRecording() {
        if (!isRecording) return
        val r = recorder
        try {
            r?.stop()
        } catch (_: Exception) {
        }
        try {
            r?.release()
        } catch (_: Exception) {
        }
        recorder = null
        isRecording = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        val file = outputFile
        val bytes = file?.takeIf { it.exists() }?.readBytes() ?: ByteArray(0)
        val picked = if (bytes.isEmpty()) null else PickedFile(file?.name ?: "recording.m4a", "audio/mp4", bytes)
        onFinished?.invoke(picked)
        onFinished = null
    }

    private fun startForegroundCompat() {
        when {
            Build.VERSION.SDK_INT >= 30 ->
                startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)

            Build.VERSION.SDK_INT >= 29 ->
                startForeground(NOTIFICATION_ID, buildNotification(), 0)

            else -> startForeground(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Запись аудио", NotificationManager.IMPORTANCE_LOW),
            )
        }
    }

    private fun buildNotification(): Notification {
        val builder =
            if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, CHANNEL_ID)
            } else {
                Notification.Builder(this)
            }
        return builder
            .setContentTitle("Идёт запись аудио")
            .setContentText("Запись выполняется в фоне")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()
    }
}
