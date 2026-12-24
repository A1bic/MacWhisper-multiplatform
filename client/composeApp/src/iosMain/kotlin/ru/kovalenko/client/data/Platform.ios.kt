package ru.kovalenko.client.data

import androidx.compose.runtime.Composable
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.memcpy
import kotlinx.cinterop.usePinned
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.CMTimeGetSeconds
import platform.AVFoundation.CMTimeMakeWithSeconds
import platform.Foundation.NSData
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.darwin.NSObject

actual fun platformName(): String = "iOS"

actual fun defaultBaseUrl(): String = "http://localhost:8080"

private class IosKeyValueStore(private val defaults: NSUserDefaults) : KeyValueStore {
    override fun get(key: String): String? = defaults.stringForKey(key)

    override fun put(key: String, value: String) {
        defaults.setObject(value, forKey = key)
    }

    override fun remove(key: String) {
        defaults.removeObjectForKey(key)
    }
}

actual fun createKeyValueStore(): KeyValueStore = IosKeyValueStore(NSUserDefaults.standardUserDefaults)

actual fun openExternalUrl(url: String) {
    val nsUrl = NSURL.URLWithString(url) ?: return
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
}

@OptIn(ExperimentalForeignApi::class)
actual fun pickAudioFile(onResult: (PickedFile?) -> Unit) {
    val delegate = IosFilePickerDelegate(onResult)
    keepDelegate = delegate
    val picker =
        UIDocumentPickerViewController(
            documentTypes = listOf("public.audio"),
            inMode = UIDocumentPickerMode.UIDocumentPickerModeImport,
        )
    picker.delegate = delegate
    rootViewController()?.presentViewController(picker, animated = true, completion = null)
}

private var keepDelegate: IosFilePickerDelegate? = null

private fun rootViewController(): UIViewController? =
    UIApplication.sharedApplication.windows.firstOrNull() as? UIViewController
        ?: UIApplication.sharedApplication.keyWindow?.rootViewController

@OptIn(ExperimentalForeignApi::class)
private class IosFilePickerDelegate(
    private val onResult: (PickedFile?) -> Unit,
) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) {
        keepDelegate = null
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        val data = url?.let { NSData.dataWithContentsOfURL(it) }
        if (url == null || data == null) {
            onResult(null)
            return
        }
        val bytes = ByteArray(data.length.toInt())
        if (bytes.isNotEmpty()) {
            bytes.usePinned { pinned ->
                data.bytes?.let { src -> memcpy(pinned.addressOf(0), src, data.length) }
            }
        }
        onResult(PickedFile(url.lastPathComponent ?: "audio", "audio/mpeg", bytes))
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        keepDelegate = null
        onResult(null)
    }
}

actual fun createAudioPlayer(onComplete: () -> Unit): AudioPlayer = IosAudioPlayer(onComplete)

@Composable
actual fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS не имеет системной кнопки «назад» — навигация через видимую стрелку в TopAppBar.
}

@Composable
actual fun updateSystemBarsAppearance(darkTheme: Boolean) {
    // iOS управляет цветом статус-бара автоматически через Info.plist и системную тему.
}

actual fun exportTextFile(fileName: String, text: String, onResult: (Boolean) -> Unit) {
    val activityVC = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    rootViewController()?.presentViewController(activityVC, animated = true, completion = null)
    onResult(true)
}

actual fun hasRecordAudioPermission(): Boolean = true

actual fun requestRecordAudioPermission(onResult: (Boolean) -> Unit) {
    onResult(true)
}

private class IosAudioRecorder : AudioRecorder {
    override fun setOnFinished(callback: (PickedFile?) -> Unit) {
    }

    override fun start() {
    }

    override fun stop() {
    }
}

actual fun createAudioRecorder(): AudioRecorder = IosAudioRecorder()

@OptIn(ExperimentalForeignApi::class)
private class IosAudioPlayer(private val onComplete: () -> Unit) : AudioPlayer {
    private var player: AVPlayer? = null
    private var observer: Any? = null

    override fun setSource(bytes: ByteArray, mimeType: String) {
        release()
        val path = NSTemporaryDirectory() + "audio_${NSUUID().UUIDString}.${mimeToExtension(mimeType)}"
        val data = bytes.usePinned { pinned -> NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong()) }
        data.writeToFile(path, atomically = true)
        val item = AVPlayerItem.playerItemWithURL(NSURL.fileURLWithPath(path))
        player = AVPlayer.playerWithPlayerItem(item)
        observer =
            NSNotificationCenter.defaultCenter.addObserverForName(
                name = AVPlayerItemDidPlayToEndTimeNotification,
                `object` = item,
                queue = null,
            ) { onComplete() }
    }

    override fun play() {
        player?.play()
    }

    override fun pause() {
        player?.pause()
    }

    override val isPlaying: Boolean
        get() = (player?.rate ?: 0f) > 0f

    override val positionMs: Long
        get() = player?.currentTime()?.let { (CMTimeGetSeconds(it) * 1000).toLong() } ?: 0

    override val durationMs: Long
        get() = player?.currentItem?.duration?.let { (CMTimeGetSeconds(it) * 1000).toLong() } ?: 0

    override fun seekTo(positionMs: Long) {
        player?.seekToTime(CMTimeMakeWithSeconds(positionMs / 1000.0, 600))
    }

    override fun release() {
        observer?.let { NSNotificationCenter.defaultCenter.removeObserver(it) }
        observer = null
        player = null
    }
}
