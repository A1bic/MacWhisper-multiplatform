package ru.kovalenko.client.data

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.result.ActivityResultLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import java.io.File
import ru.kovalenko.client.RecordingService

object AppContext {
    lateinit var context: Context
        private set

    val prefs: SharedPreferences by lazy {
        context.getSharedPreferences("macwhisper", Context.MODE_PRIVATE)
    }

    fun init(ctx: Context) {
        context = ctx.applicationContext
    }
}

private class AndroidKeyValueStore(private val prefs: SharedPreferences) : KeyValueStore {
    override fun get(key: String): String? = prefs.getString(key, null)

    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

object FilePickerDelegate {
    private var launcher: ActivityResultLauncher<String>? = null
    private var pending: ((PickedFile?) -> Unit)? = null

    fun register(value: ActivityResultLauncher<String>) {
        launcher = value
    }

    fun pick(onResult: (PickedFile?) -> Unit) {
        val launch = launcher
        if (launch == null) {
            onResult(null)
            return
        }
        pending = onResult
        launch.launch("audio/*")
    }

    fun handleResult(uri: Uri?) {
        val callback = pending ?: return
        pending = null
        if (uri == null) {
            callback(null)
            return
        }
        try {
            val context = AppContext.context
            val name = queryName(context, uri) ?: "audio"
            val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val bytes =
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            callback(PickedFile(name, mime, bytes))
        } catch (e: Exception) {
            callback(null)
        }
    }

    private fun queryName(context: Context, uri: Uri): String? {
        var name: String? = null
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) name = cursor.getString(index)
                }
            }
        }
        return name
    }
}

actual fun platformName(): String = "Android"

actual fun defaultBaseUrl(): String = "http://10.0.2.2:8080"

actual fun createKeyValueStore(): KeyValueStore = AndroidKeyValueStore(AppContext.prefs)

actual fun pickAudioFile(onResult: (PickedFile?) -> Unit) {
    FilePickerDelegate.pick(onResult)
}

actual fun openExternalUrl(url: String) {
    val context = AppContext.context
    val intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    runCatching { context.startActivity(intent) }
}

actual fun createAudioPlayer(onComplete: () -> Unit): AudioPlayer = AndroidAudioPlayer(onComplete)

@Composable
actual fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun updateSystemBarsAppearance(darkTheme: Boolean) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
        }
    }
}

object ExportDelegate {
    private var launcher: ActivityResultLauncher<String>? = null
    private var pending: Triple<String, String, (Boolean) -> Unit>? = null

    fun register(value: ActivityResultLauncher<String>) {
        launcher = value
    }

    fun pick(fileName: String, text: String, onResult: (Boolean) -> Unit) {
        pending = Triple(fileName, text, onResult)
        val launch = launcher
        if (launch == null) {
            onResult(false)
            return
        }
        launch.launch(fileName)
    }

    fun handleResult(uri: Uri?) {
        val (_, text, onResult) = pending ?: return
        pending = null
        if (uri == null) {
            onResult(false)
            return
        }
        val ok =
            runCatching {
                AppContext.context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) }
                true
            }.getOrDefault(false)
        onResult(ok)
    }
}

actual fun exportTextFile(fileName: String, text: String, onResult: (Boolean) -> Unit) {
    ExportDelegate.pick(fileName, text, onResult)
}

private class AndroidAudioPlayer(private val onComplete: () -> Unit) : AudioPlayer {
    private var player: MediaPlayer? = null

    override fun setSource(bytes: ByteArray, mimeType: String) {
        release()
        val file =
            File(
                AppContext.context.cacheDir,
                "audio_${System.currentTimeMillis()}.${mimeToExtension(mimeType)}",
            )
        file.writeBytes(bytes)
        player =
            MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { onComplete() }
                prepare()
            }
    }

    override fun play() {
        player?.start()
    }

    override fun pause() {
        player?.pause()
    }

    override val isPlaying: Boolean
        get() = player?.isPlaying == true

    override val positionMs: Long
        get() = player?.currentPosition?.toLong() ?: 0

    override val durationMs: Long
        get() = player?.duration?.toLong() ?: 0

    override fun seekTo(positionMs: Long) {
        player?.seekTo(positionMs.toInt())
    }

    override fun release() {
        player?.release()
        player = null
    }
}

object PermissionDelegate {
    private var launcher: ActivityResultLauncher<String>? = null
    private var pending: ((Boolean) -> Unit)? = null

    fun register(value: ActivityResultLauncher<String>) {
        launcher = value
    }

    fun request(onResult: (Boolean) -> Unit) {
        pending = onResult
        val launch = launcher
        if (launch == null) {
            onResult(false)
            return
        }
        launch.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun handleResult(granted: Boolean) {
        val callback = pending ?: return
        pending = null
        callback(granted)
    }
}

actual fun hasRecordAudioPermission(): Boolean =
    ContextCompat.checkSelfPermission(AppContext.context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

actual fun requestRecordAudioPermission(onResult: (Boolean) -> Unit) {
    PermissionDelegate.request(onResult)
}

private class AndroidAudioRecorder : AudioRecorder {
    private var finished: ((PickedFile?) -> Unit)? = null

    override fun setOnFinished(callback: (PickedFile?) -> Unit) {
        finished = callback
    }

    override fun start() {
        RecordingService.onFinished = finished
        RecordingService.start(AppContext.context)
    }

    override fun stop() {
        RecordingService.stop(AppContext.context)
    }
}

actual fun createAudioRecorder(): AudioRecorder = AndroidAudioRecorder()
