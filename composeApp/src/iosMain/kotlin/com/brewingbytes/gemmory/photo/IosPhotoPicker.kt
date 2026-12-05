package com.brewingbytes.gemmory.photo

import androidx.compose.ui.graphics.asComposeImageBitmap
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSProgress
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerConfigurationAssetRepresentationModeCurrent
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/** What the gallery's "New from photo" opens on iOS, and the "Getting your photo…" Cancel (design D6). */
interface PhotoPicking {
    /**
     * Shows the picker. A cancelled picker calls nothing (back to the gallery with no message, design D4). A picked
     * photo calls [onFetching] at once, then [onPicked] with a file URL of the app's own copy in `tmp/`, or
     * [onUnavailable] when the copy fails (offline, iCloud). All on the main thread.
     */
    fun pick(onFetching: () -> Unit, onPicked: (String) -> Unit, onUnavailable: () -> Unit)

    /** "Cancel": stops the copy; a copy that arrives anyway is deleted and nothing is called. */
    fun cancel()
}

/**
 * PHPicker (design D6): one image, `.current` representation (a HEIC stays HEIC, a Live Photo gives its still), and no
 * Photos permission, since the picker runs outside the app and hands over only what the player picks. The picker's
 * file disappears once its callback returns, so it is copied into `tmp/` there; the decoder deletes the copy.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosPhotoPicker(private val host: () -> UIViewController?) : PhotoPicking {
    /** Bumped by each pick and each cancel, so a late copy from an earlier pick is dropped. Main thread only. */
    private var generation = 0
    private var progress: NSProgress? = null

    /** PHPicker holds its delegate weakly. */
    private var delegate: Delegate? = null

    override fun pick(onFetching: () -> Unit, onPicked: (String) -> Unit, onUnavailable: () -> Unit) {
        val presenter = host() ?: return
        val configuration = PHPickerConfiguration().apply {
            selectionLimit = 1
            filter = PHPickerFilter.imagesFilter
            preferredAssetRepresentationMode = PHPickerConfigurationAssetRepresentationModeCurrent
        }
        val picker = PHPickerViewController(configuration)
        delegate = Delegate { results ->
            picker.dismissViewControllerAnimated(true, completion = null)
            delegate = null
            val result = results.firstOrNull() as? PHPickerResult ?: return@Delegate
            load(result, onFetching, onPicked, onUnavailable)
        }
        picker.delegate = delegate
        presenter.presentViewController(picker, animated = true, completion = null)
    }

    override fun cancel() {
        generation++
        progress?.cancel()
        progress = null
    }

    private fun load(result: PHPickerResult, onFetching: () -> Unit, onPicked: (String) -> Unit, onUnavailable: () -> Unit) {
        val provider = result.itemProvider
        val type = UTTypeImage.identifier
        onFetching()
        val mine = ++generation
        if (!provider.hasItemConformingToTypeIdentifier(type)) {
            onUnavailable()
            return
        }
        progress = provider.loadFileRepresentationForTypeIdentifier(type) { url: NSURL?, _: NSError? ->
            // On a background queue; the file at url is deleted when this block returns.
            val copy = url?.let(::copyToTmp)
            dispatch_async(dispatch_get_main_queue()) {
                if (mine != generation) {
                    copy?.let { NSFileManager.defaultManager.removeItemAtURL(it, error = null) }
                    return@dispatch_async
                }
                progress = null
                val path = copy?.absoluteString
                if (path == null) onUnavailable() else onPicked(path)
            }
        }
    }

    private class Delegate(private val done: (List<*>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) = done(didFinishPicking)
    }

    private companion object {
        fun copyToTmp(url: NSURL): NSURL? {
            val extension = url.pathExtension?.takeIf { it.isNotEmpty() } ?: "img"
            val target = NSURL.fileURLWithPath(NSTemporaryDirectory() + "pick-" + NSUUID().UUIDString + "." + extension)
            return target.takeIf { NSFileManager.defaultManager.copyItemAtURL(url, toURL = it, error = null) }
        }
    }
}

/**
 * `-photo-fixture` (UI tests only): PHPicker runs outside the app, so the screenshot test can't pick from it. This
 * stands in for a photo that takes [delayMs] to arrive (8 s: long enough for a slow CI iPad to screenshot the
 * state and tap Cancel before it lands): "Getting your photo…" shows meanwhile, then a drawn 4:3 photo
 * goes through the real decoder, crop, face check and converter.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class FixturePhotoPicker(private val delayMs: Long = 8_000) : PhotoPicking {
    private var generation = 0

    override fun pick(onFetching: () -> Unit, onPicked: (String) -> Unit, onUnavailable: () -> Unit) {
        onFetching()
        val mine = ++generation
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, delayMs * 1_000_000), dispatch_get_main_queue()) {
            if (mine != generation) return@dispatch_after
            val path = writeFixture()
            if (path == null) onUnavailable() else onPicked(path)
        }
    }

    override fun cancel() {
        generation++
    }

    private fun writeFixture(): String? {
        val bitmap = Bitmap().apply { allocN32Pixels(WIDTH, HEIGHT, opaque = true) }
        Canvas(bitmap).apply {
            // Sky, sea and a sun: a few clear colors so each size converts to a readable gem picture.
            drawRect(Rect.makeWH(WIDTH.toFloat(), HEIGHT * 0.6f), Paint().apply { color = 0xFF7EB6E0.toInt() })
            drawRect(Rect.makeXYWH(0f, HEIGHT * 0.6f, WIDTH.toFloat(), HEIGHT * 0.4f), Paint().apply { color = 0xFF1E4E79.toInt() })
            drawCircle(WIDTH * 0.7f, HEIGHT * 0.35f, HEIGHT * 0.15f, Paint().apply { color = 0xFFF2C14E.toInt() })
            drawRect(Rect.makeXYWH(WIDTH * 0.15f, HEIGHT * 0.45f, WIDTH * 0.2f, HEIGHT * 0.2f), Paint().apply { color = 0xFFB5523B.toInt() })
        }
        val jpeg = IosPhotoDecoder().jpeg(bitmap.asComposeImageBitmap(), 90)
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + "pick-fixture-" + NSUUID().UUIDString + ".jpg")
        val written = jpeg.usePinned { NSData.create(bytes = it.addressOf(0), length = jpeg.size.toULong()) }.writeToURL(url, atomically = true)
        return if (written) url.absoluteString else null
    }

    private companion object {
        const val WIDTH = 1200
        const val HEIGHT = 900
    }
}
