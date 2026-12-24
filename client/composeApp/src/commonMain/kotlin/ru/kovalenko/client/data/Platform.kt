package ru.kovalenko.client.data

import androidx.compose.runtime.Composable

expect fun platformName(): String

expect fun defaultBaseUrl(): String

expect fun createKeyValueStore(): KeyValueStore

expect fun pickAudioFile(onResult: (PickedFile?) -> Unit)

expect fun openExternalUrl(url: String)

interface KeyValueStore {
    fun get(key: String): String?

    fun put(key: String, value: String)

    fun remove(key: String)
}

class PickedFile(
    val name: String,
    val mimeType: String,
    val bytes: ByteArray,
)

interface AudioPlayer {
    fun setSource(bytes: ByteArray, mimeType: String)

    fun play()

    fun pause()

    val isPlaying: Boolean

    val positionMs: Long

    val durationMs: Long

    fun seekTo(positionMs: Long)

    fun release()
}

expect fun createAudioPlayer(onComplete: () -> Unit): AudioPlayer

interface AudioRecorder {
    fun start()

    fun stop()

    fun setOnFinished(callback: (PickedFile?) -> Unit)
}

expect fun createAudioRecorder(): AudioRecorder

expect fun hasRecordAudioPermission(): Boolean

expect fun requestRecordAudioPermission(onResult: (Boolean) -> Unit)

@Composable
expect fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit)

@Composable
expect fun updateSystemBarsAppearance(darkTheme: Boolean)

expect fun exportTextFile(fileName: String, text: String, onResult: (Boolean) -> Unit)

fun mimeToExtension(mimeType: String): String =
    when (mimeType) {
        "audio/mp4", "audio/m4a", "audio/x-m4a" -> "m4a"
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/ogg", "application/ogg" -> "ogg"
        "audio/aac" -> "aac"
        "audio/flac", "audio/x-flac" -> "flac"
        else -> "audio"
    }
