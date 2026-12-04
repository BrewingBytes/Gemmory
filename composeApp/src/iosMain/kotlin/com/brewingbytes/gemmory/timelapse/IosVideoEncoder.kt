package com.brewingbytes.gemmory.timelapse

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import org.jetbrains.skia.Paint as SkPaint
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.brewingbytes.gemmory.render.ArtAssets
import com.brewingbytes.gemmory.render.EndCardRects
import com.brewingbytes.gemmory.render.FrameArt
import com.brewingbytes.gemmory.render.decodeImage
import com.brewingbytes.gemmory.render.encodePng
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.rawValue
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import platform.AVFoundation.AVAssetWriter
import platform.AVFoundation.AVAssetWriterInput
import platform.AVFoundation.AVAssetWriterInputPixelBufferAdaptor
import platform.AVFoundation.AVAssetWriterStatusCompleted
import platform.AVFoundation.AVAssetWriterStatusWriting
import platform.AVFoundation.AVFileTypeMPEG4
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVVideoAllowFrameReorderingKey
import platform.AVFoundation.AVVideoAverageBitRateKey
import platform.AVFoundation.AVVideoCodecKey
import platform.AVFoundation.AVVideoCodecTypeH264
import platform.AVFoundation.AVVideoCompressionPropertiesKey
import platform.AVFoundation.AVVideoExpectedSourceFrameRateKey
import platform.AVFoundation.AVVideoHeightKey
import platform.AVFoundation.AVVideoMaxKeyFrameIntervalKey
import platform.AVFoundation.AVVideoProfileLevelH264HighAutoLevel
import platform.AVFoundation.AVVideoProfileLevelKey
import platform.AVFoundation.AVVideoWidthKey
import platform.CoreMedia.CMTimeMake
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferPoolCreatePixelBuffer
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.CVPixelBufferRefVar
import platform.CoreVideo.CVPixelBufferRelease
import platform.CoreVideo.kCVPixelBufferHeightKey
import platform.CoreVideo.kCVPixelBufferIOSurfacePropertiesKey
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelBufferWidthKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLVolumeAvailableCapacityForImportantUsageKey
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.posix.usleep
import kotlin.concurrent.AtomicInt

/**
 * [EncodeBackend] on iOS (Stage 2, T65; gemmory-ios.md R1-4): the shared `FrameArt` draws the layers once per attempt
 * (the canvas gets each frame's new gems), Skia composites them per frame on the CPU straight into a `CVPixelBuffer`
 * from the writer's pool, and `AVAssetWriter` encodes H.264 into the partial MP4, each frame at its [VideoPlan] time. The
 * layers and the composite order are Android's `GlFrameWriter`'s: band, canvas, the photo at its opacity, the overlay,
 * and on end-card frames the band, a black dim, the card and the canvas at its picture rect fading in over all of it.
 *
 * The compositing needs no GPU (founder, 2026-12-04: Skia on the CPU rather than the planned Core Image, which renders
 * nothing without one, so it couldn't run in the unit tests, and which iOS takes from a backgrounded app, eng D22): an
 * encode keeps going in the background for as long as iOS lets the app run there.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosVideoEncoder(
    private val request: IosEncodeRequest,
    private val partialOf: (EncodeTarget?) -> String,
    private val assets: () -> ArtAssets,
    private val cachesDir: String,
) : EncodeBackend {
    private val plan: VideoPlan by lazy {
        when (request.frame) {
            ShareFrame.CLIP -> ClipFramePlan(request.log.size)
            ShareFrame.FEED -> FeedFramePlan(request.log.size, photoHook = sourceBytes != null)
            ShareFrame.PLAYER -> FramePlan(request.log.size, photoIntro = sourceBytes != null, endCard = request.endCard)
        }
    }

    /** The cropped source photo, read once per attempt chain; null without one or when it can't be read. */
    private val sourceBytes: ByteArray? by lazy { runCatching { request.source?.invoke() }.getOrNull() }

    override fun probe(target: EncodeTarget): String? =
        // H.264 at 1080×1920 and 720×1280 is on every iPhone and iPad iOS 18 runs on; the writer still checks below.
        if (target.width % 2 == 0 && target.height % 2 == 0) CODEC else null

    override fun encode(target: EncodeTarget, codec: String, onFrame: (Int, Int) -> Unit, checkCancelled: () -> Unit) {
        val output = partialOf(target)
        NSFileManager.defaultManager.createDirectoryAtPath(output.substringBeforeLast('/'), true, null, null)
        NSFileManager.defaultManager.removeItemAtPath(output, null)
        val w = target.width
        val h = target.height
        val writer = memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVAssetWriter.assetWriterWithURL(NSURL.fileURLWithPath(output), AVFileTypeMPEG4, error.ptr)
                ?: throw EncodeFailure(EncodeStage.CONFIGURE, NsException(error.value))
        }
        val settings = mapOf<Any?, Any?>(
            AVVideoCodecKey to AVVideoCodecTypeH264,
            AVVideoWidthKey to w,
            AVVideoHeightKey to h,
            AVVideoCompressionPropertiesKey to mapOf<Any?, Any?>(
                AVVideoAverageBitRateKey to target.bitrate,
                AVVideoExpectedSourceFrameRateKey to target.fps,
                // One key frame a second and no B-frames, as Android's MediaCodec setup.
                AVVideoMaxKeyFrameIntervalKey to target.fps,
                AVVideoAllowFrameReorderingKey to false,
                AVVideoProfileLevelKey to AVVideoProfileLevelH264HighAutoLevel,
            ),
        )
        if (!writer.canApplyOutputSettings(settings, AVMediaTypeVideo)) {
            throw EncodeFailure(EncodeStage.CONFIGURE, IllegalStateException("the writer refuses H.264 at $target"))
        }
        val input = AVAssetWriterInput.assetWriterInputWithMediaType(AVMediaTypeVideo, settings)
        input.expectsMediaDataInRealTime = false
        val adaptor = AVAssetWriterInputPixelBufferAdaptor.assetWriterInputPixelBufferAdaptorWithAssetWriterInput(
            input,
            mapOf<Any?, Any?>(
                kCVPixelBufferPixelFormatTypeKey.toNs() to kCVPixelFormatType_32BGRA,
                kCVPixelBufferWidthKey.toNs() to w,
                kCVPixelBufferHeightKey.toNs() to h,
                kCVPixelBufferIOSurfacePropertiesKey.toNs() to emptyMap<Any?, Any?>(),
            ),
        )
        if (!writer.canAddInput(input)) throw EncodeFailure(EncodeStage.CONFIGURE, IllegalStateException("can't add the video input"))
        writer.addInput(input)
        if (!writer.startWriting()) throw EncodeFailure(EncodeStage.CONFIGURE, NsException(writer.error))
        var finished = false
        try {
            writer.startSessionAtSourceTime(CMTimeMake(0, US))
            // The frame's text layout and fonts run here (the shared renderer): a failure is the setup's.
            val art = try {
                FrameArt(request.frameRequest(), assets(), measurer(), w, h, ::photo)
            } catch (e: Exception) {
                throw EncodeFailure(EncodeStage.CONFIGURE, e)
            }
            val layers = Layers(art)
            for (i in 0 until plan.frameCount) {
                checkCancelled()
                while (!input.readyForMoreMediaData) {
                    checkCancelled()
                    if (writer.status != AVAssetWriterStatusWriting) throw EncodeFailure(EncodeStage.ENCODE, NsException(writer.error))
                    usleep(1_000u)
                }
                try {
                    val frame = plan.frame(i)
                    val (changed, photoAlpha) = art.apply(frame)
                    if (changed) layers.canvasChanged()
                    val endCard = (frame as? Frame.EndCard)?.let { art.endCard(it.alpha) }
                    val pool = adaptor.pixelBufferPool ?: throw IllegalStateException("no pixel buffer pool")
                    memScoped {
                        val buffer = alloc<CVPixelBufferRefVar>()
                        val status = CVPixelBufferPoolCreatePixelBuffer(null, pool, buffer.ptr)
                        val pixels = buffer.value
                        check(status == 0 && pixels != null) { "CVPixelBufferPoolCreatePixelBuffer: $status" }
                        try {
                            CVPixelBufferLockBaseAddress(pixels, 0u)
                            try {
                                val base = CVPixelBufferGetBaseAddress(pixels) ?: throw IllegalStateException("no pixel buffer memory")
                                val info = ImageInfo(w, h, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
                                val surface = Surface.makeRasterDirect(info, base.rawValue, CVPixelBufferGetBytesPerRow(pixels).toInt())
                                try {
                                    layers.draw(surface.canvas, photoAlpha, endCard)
                                } finally {
                                    surface.close()
                                }
                            } finally {
                                CVPixelBufferUnlockBaseAddress(pixels, 0u)
                            }
                            if (!adaptor.appendPixelBuffer(pixels, CMTimeMake(plan.presentationTimeUs(i), US))) {
                                throw NsException(writer.error)
                            }
                        } finally {
                            CVPixelBufferRelease(pixels)
                        }
                    }
                } catch (e: EncodeFailure) {
                    throw e
                } catch (e: Exception) {
                    throw EncodeFailure(EncodeStage.ENCODE, e)
                }
                onFrame(i + 1, plan.frameCount)
            }
            input.markAsFinished()
            val done = AtomicInt(0)
            writer.finishWritingWithCompletionHandler { done.value = 1 }
            // Writing the index can take a moment after the last frame; a Cancel still stops it.
            while (done.value == 0) {
                checkCancelled()
                usleep(2_000u)
            }
            if (writer.status != AVAssetWriterStatusCompleted) throw EncodeFailure(EncodeStage.MUX, NsException(writer.error))
            finished = true
        } finally {
            if (!finished) writer.cancelWriting()
        }
    }

    override fun renderPicture() {
        val out = partialOf(null)
        NSFileManager.defaultManager.createDirectoryAtPath(out.substringBeforeLast('/'), true, null, null)
        val png = FrameArt.beforeAfter(request.frameRequest(), assets(), measurer(), ::photo).encodePng()
        val data = png.usePinned { NSData.create(bytes = it.addressOf(0), length = png.size.toULong()) }
        if (!data.writeToFile(out, atomically = true)) throw IllegalStateException("couldn't write the picture")
    }

    override fun discard(target: EncodeTarget?) {
        NSFileManager.defaultManager.removeItemAtPath(partialOf(target), null)
    }

    /** Out of space anywhere in the chain (Foundation's, AVFoundation's or POSIX's), or almost nothing left now. */
    override fun isDiskFull(error: Throwable): Boolean {
        val codes = generateSequence(error) { it.cause }.filterIsInstance<NsException>().map { it.code }.toList()
        if (codes.any { it in DISK_FULL_CODES }) return true
        return runCatching { freeBytes() < LOW_SPACE_BYTES }.getOrDefault(false)
    }

    /** The space iOS would free for an important write (it purges caches of other apps for one). */
    override fun freeBytes(): Long {
        val values = NSURL.fileURLWithPath(cachesDir).resourceValuesForKeys(listOf(NSURLVolumeAvailableCapacityForImportantUsageKey), null)
        return (values?.get(NSURLVolumeAvailableCapacityForImportantUsageKey) as? NSNumber)?.longLongValue ?: Long.MAX_VALUE
    }

    /** The cropped photo at the canvas's size; null if there's none or it can't be read (the intro is tints only). */
    private fun photo(width: Int, height: Int): ImageBitmap? {
        val decoded = sourceBytes?.let(::decodeImage) ?: return null
        if (decoded.width == width && decoded.height == height) return decoded
        return ImageBitmap(width, height).also { Canvas(it).drawImageRect(decoded, dstSize = IntSize(width, height), paint = Paint()) }
    }

    /**
     * The frame's layers as Skia images, drawn in `GlFrameWriter`'s order: the static ones made once, the canvas again
     * whenever [canvasChanged].
     */
    private class Layers(private val art: FrameArt) {
        private val frame = Rect.makeWH(art.width.toFloat(), art.height.toFloat())
        private val band = imageOf(art.background)
        private val photo = art.source?.let(::imageOf)
        private val overlay = art.overlay?.let(::imageOf)
        private val card = art.card?.let(::imageOf)
        private var canvas = imageOf(art.canvas)
        private val black = SkPaint().apply { color = 0xFF000000.toInt() }

        fun canvasChanged() {
            canvas.close()
            canvas = imageOf(art.canvas)
        }

        fun draw(c: org.jetbrains.skia.Canvas, photoAlpha: Float, endCard: EndCardRects?) {
            draw(c, band, frame, NEAREST, OPAQUE)
            draw(c, canvas, rectOf(art.boardRect), NEAREST, OPAQUE)
            if (photo != null && photoAlpha > 0f) draw(c, photo, rectOf(art.boardRect), LINEAR, paint(photoAlpha))
            val overlayRect = art.overlayRect
            if (overlay != null && overlayRect != null) draw(c, overlay, rectOf(overlayRect), NEAREST, null)
            if (endCard != null) {
                val a = endCard.alpha
                draw(c, band, frame, NEAREST, paint(a))
                c.drawRect(frame, black.setAlphaf(endCard.dim * a))
                // The card layer holds the picture's shadow, so the canvas goes over it.
                if (card != null) draw(c, card, rectOf(endCard.content), LINEAR, paint(a))
                draw(c, canvas, rectOf(endCard.picture), LINEAR, paint(a))
            }
        }

        private fun rectOf(r: BoardRect) = Rect.makeLTRB(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())

        private fun paint(alpha: Float) = SkPaint().setAlphaf(alpha)

        /** All of [image] into [dst]. */
        private fun draw(c: org.jetbrains.skia.Canvas, image: Image, dst: Rect, sampling: FilterMipmap, paint: SkPaint?) =
            c.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), dst, sampling, paint, true)

        /** An immutable copy of [bitmap]'s pixels: the canvas bitmap keeps changing under it. */
        private fun imageOf(bitmap: ImageBitmap): Image = Image.makeFromBitmap(bitmap.asSkiaBitmap().makeClone().apply { setImmutable() })

        private companion object {
            val NEAREST = FilterMipmap(FilterMode.NEAREST, MipmapMode.NONE)
            val LINEAR = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
            val OPAQUE: SkPaint? = null
        }
    }

    /** An `NSError` as a Kotlin exception: domain and code only, never a path (non-fatal reports, eng E1). */
    class NsException(error: NSError?) : Exception("${error?.domain} ${error?.code}") {
        val code: Long = error?.code ?: 0
    }

    companion object {
        const val CODEC = "avfoundation.h264"
        private const val US = 1_000_000

        /** NSFileWriteOutOfSpaceError, AVErrorDiskFull, AVErrorOutOfMemory's neighbour excluded; ENOSPC. */
        private val DISK_FULL_CODES = setOf(640L, -11807L, 28L)
        private const val LOW_SPACE_BYTES = 8L * 1024 * 1024

        /** Lays text out in px, as the frame's sizes are. */
        fun measurer() = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)
    }
}

/** A CoreFoundation string key (`kCVPixelBuffer…Key`) as the Foundation string a Kotlin map can hold. */
@OptIn(ExperimentalForeignApi::class)
private fun platform.CoreFoundation.CFStringRef?.toNs(): Any? = platform.Foundation.CFBridgingRelease(platform.CoreFoundation.CFRetain(this))
