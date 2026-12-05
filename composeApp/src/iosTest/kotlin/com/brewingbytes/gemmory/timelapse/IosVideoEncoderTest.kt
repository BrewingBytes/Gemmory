package com.brewingbytes.gemmory.timelapse

import com.brewingbytes.gemmory.converter.Lab
import com.brewingbytes.gemmory.converter.PaletteColor
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.copy.Words
import com.brewingbytes.gemmory.render.decodeImage
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.coroutines.test.runTest
import platform.AVFoundation.AVAssetReader
import platform.AVFoundation.AVAssetReaderStatusCompleted
import platform.AVFoundation.AVAssetReaderTrackOutput
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMediaTypeVideo
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.naturalSize
import platform.AVFoundation.tracksWithMediaType
import platform.CoreMedia.CMSampleBufferGetImageBuffer
import platform.CoreFoundation.CFRelease
import platform.CoreVideo.CVPixelBufferGetBaseAddress
import platform.CoreVideo.CVPixelBufferGetBytesPerRow
import platform.CoreVideo.CVPixelBufferLockBaseAddress
import platform.CoreVideo.CVPixelBufferUnlockBaseAddress
import platform.CoreVideo.kCVPixelBufferLock_ReadOnly
import platform.CoreVideo.kCVPixelBufferPixelFormatTypeKey
import platform.CoreVideo.kCVPixelFormatType_32BGRA
import platform.Foundation.CFBridgingRelease
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned

/**
 * The iOS time-lapse encoder (Stage 2, T65) on the simulator: the shared frame composited by Skia on the CPU into AVAssetWriter.
 * Each video is decoded again: every frame of the plan is in it at the target's size, the picture is upright, and a
 * non-VIP share ends on the end card. The largest canvas's full 1080 encode prints its time and is recorded against
 * eng D20 (the gate itself is on the iPhone 17 Pro).
 */
@OptIn(ExperimentalForeignApi::class)
class IosVideoEncoderTest {
    private val dir = NSTemporaryDirectory() + "encoder-test"
    private val ref = CanvasRef(CanvasKind.BUNDLED, "lighthouse")

    @AfterTest
    fun tearDown() {
        NSFileManager.defaultManager.removeItemAtPath(dir, null)
    }

    /** One light color on every cell: the gems are bright, the band behind them is the same color darkened to 45%. */
    private fun light(width: Int, height: Int) = Pattern(
        width = width,
        height = height,
        palette = listOf(PaletteColor(1, 0xFFF2F2F2.toInt(), Lab(95.0, 0.0, 0.0))),
        cells = IntArray(width * height),
    )

    private fun encoder(request: IosEncodeRequest, words: Words) =
        IosVideoEncoder(request, { t -> "$dir/${t?.let { "${it.width}x${it.height}.mp4" } ?: "picture.png"}.partial" }, { IosArtAssets(words) { null } }, NSTemporaryDirectory())

    private fun encode(request: IosEncodeRequest, words: Words, target: EncodeTarget): String {
        val e = encoder(request, words)
        var frames = 0
        e.encode(target, assertNotNull(e.probe(target)), { done, _ -> frames = done }, {})
        val partial = "$dir/${target.width}x${target.height}.mp4.partial"
        assertTrue(frames > 0)
        // Published as .mp4, as EncodeManager does: AVAsset reads the type from the name.
        val path = partial.removeSuffix(".partial")
        assertTrue(NsEncodeFiles(dir).rename(partial, path))
        return path
    }

    @Test
    fun aVipShareIsEveryFrameOfThePlanUprightAtTheTargetSize() = runTest {
        val words = Words.preload("en")
        val pattern = light(4, 4)
        val path = encode(IosEncodeRequest(ref, pattern, IntArray(16) { it }, "Lighthouse", watermark = false), words, EncodeTarget.HD)
        val video = Decoded(path)
        assertEquals(720 to 1280, video.size)
        assertEquals(FramePlan.TOTAL_FRAMES, video.frames, "450 frames, none dropped")
        // The held picture (VIP: the whole frame is its area, lifted 140 at 1080): the square board covers y 187-907.
        val board = ShareLayout.of(720, 1280, 4, 4, branded = false).board
        val hold = assertNotNull(video.hold)
        val inBoard = hold.luma(360, board.top + 12)
        val belowBoard = hold.luma(360, board.bottom + 60)
        assertTrue(inBoard > 180, "gems at the board's top ($inBoard): upright, not mirrored")
        assertTrue(belowBoard < 150, "the band under the board ($belowBoard)")
    }

    @Test
    fun aNonVipShareEndsOnTheEndCard() = runTest {
        val words = Words.preload("en")
        val path = encode(IosEncodeRequest(ref, light(4, 4), IntArray(16) { it }, "Lighthouse", watermark = true), words, EncodeTarget.HD)
        assertEquals(FramePlan(16, photoIntro = false, endCard = true).frameCount, Decoded(path).frames, "504 frames with the end card")
    }

    @Test
    fun theBeforeAfterPictureIsAPng() = runTest {
        val words = Words.preload("ja")
        val e = encoder(IosEncodeRequest(ref, light(4, 3), IntArray(6) { it }, "灯台", watermark = true), words)
        e.renderPicture()
        val bytes = NSData.dataWithContentsOfFile("$dir/picture.png.partial")
        val image = assertNotNull(bytes?.let { d -> ByteArray(d.length.toInt()).also { b -> b.usePinned { memcpy(it.addressOf(0), d.bytes, d.length) } } }?.let(::decodeImage))
        assertEquals(1080 to 1920, image.width to image.height)
    }

    @Test
    fun aCancelStopsBetweenFrames() = runTest {
        val words = Words.preload("en")
        val e = encoder(IosEncodeRequest(ref, light(4, 4), IntArray(16) { it }, "Lighthouse", watermark = false), words)
        var frames = 0
        assertFailsWith<IllegalStateException> {
            e.encode(EncodeTarget.HD, IosVideoEncoder.CODEC, { done, _ -> frames = done }, { if (frames >= 10) throw IllegalStateException("cancelled") })
        }
        assertEquals(10, frames)
    }

    @Test
    fun theLargestCanvasAt1080IsTimed() = runTest {
        val words = Words.preload("en")
        val pattern = light(122, 122)
        val started = TimeSource.Monotonic.markNow()
        val path = encode(IosEncodeRequest(ref, pattern, IntArray(pattern.cells.size) { it }, "Lighthouse", watermark = true), words, EncodeTarget.FULL_HD)
        val took = started.elapsedNow()
        val video = Decoded(path)
        assertEquals(1080 to 1920, video.size)
        assertEquals(FramePlan(pattern.cells.size, photoIntro = false, endCard = true).frameCount, video.frames)
        val device = NSProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"] ?: "device"
        println("eng D20: 122x122 at 1080x1920 with the end card, ${video.frames} frames in ${took.inWholeMilliseconds} ms on $device")
    }

    /** A decoded MP4: its size, its frame count and the frame 30 before the end of the build (the hold starts after). */
    private class Decoded(path: String) {
        val size: Pair<Int, Int>
        var frames = 0
            private set
        var hold: Frame? = null
            private set

        init {
            val asset = AVURLAsset.URLAssetWithURL(NSURL.fileURLWithPath(path), null)
            @Suppress("DEPRECATION")
            val track = asset.tracksWithMediaType(AVMediaTypeVideo).first() as AVAssetTrack
            size = track.naturalSize.useContents { width.toInt() to height.toInt() }
            val reader = AVAssetReader.assetReaderWithAsset(asset, null)!!
            val output = AVAssetReaderTrackOutput.assetReaderTrackOutputWithTrack(
                track,
                mapOf<Any?, Any?>(CFBridgingRelease(platform.CoreFoundation.CFRetain(kCVPixelBufferPixelFormatTypeKey)) to kCVPixelFormatType_32BGRA),
            )
            reader.addOutput(output)
            check(reader.startReading()) { "can't read the video back" }
            while (true) {
                val sample = output.copyNextSampleBuffer() ?: break
                if (frames == HOLD_FRAME) hold = Frame.of(sample)
                frames++
                CFRelease(sample)
            }
            check(reader.status == AVAssetReaderStatusCompleted) { "reading stopped: ${reader.error?.code}" }
        }
    }

    /** One decoded frame's BGRA pixels. */
    private class Frame(private val bytes: ByteArray, private val stride: Int) {
        fun luma(x: Int, y: Int): Int {
            val i = y * stride + x * 4
            val b = bytes[i].toInt() and 0xFF
            val g = bytes[i + 1].toInt() and 0xFF
            val r = bytes[i + 2].toInt() and 0xFF
            return (r * 299 + g * 587 + b * 114) / 1000
        }

        companion object {
            fun of(sample: platform.CoreMedia.CMSampleBufferRef): Frame {
                val buffer = CMSampleBufferGetImageBuffer(sample)!!
                CVPixelBufferLockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
                try {
                    val stride = CVPixelBufferGetBytesPerRow(buffer).toInt()
                    val base = CVPixelBufferGetBaseAddress(buffer)!!.reinterpret<UByteVar>()
                    val height = platform.CoreVideo.CVPixelBufferGetHeight(buffer).toInt()
                    return Frame(ByteArray(stride * height) { base[it].toByte() }, stride)
                } finally {
                    CVPixelBufferUnlockBaseAddress(buffer, kCVPixelBufferLock_ReadOnly)
                }
            }
        }
    }

    private companion object {
        /** Inside the 60-frame hold of a 450-frame share (30 intro + 360 build). */
        const val HOLD_FRAME = 420
    }
}
