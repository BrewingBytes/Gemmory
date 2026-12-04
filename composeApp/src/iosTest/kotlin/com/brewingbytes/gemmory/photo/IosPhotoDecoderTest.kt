package com.brewingbytes.gemmory.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.unit.IntRect
import com.brewingbytes.gemmory.converter.FaceCheck
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFURLRef
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGImageRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.ImageIO.CGImageDestinationAddImage
import platform.ImageIO.CGImageDestinationCreateWithURL
import platform.ImageIO.CGImageDestinationFinalize
import platform.ImageIO.kCGImagePropertyOrientation
import platform.UniformTypeIdentifiers.UTTypeJPEG
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.TimeSource

/**
 * The iOS [PhotoDecoder] (Stage 2, T65; eng plan: "an XCTest with a rotated JPEG"): the EXIF orientation is applied,
 * the long edge is capped and never raised, the picker's copy in `tmp/` is gone after the decode, and crop and JPEG
 * keep the pixels. Plus Vision's face check on a picture with no face, inside its 1 s budget.
 */
@OptIn(ExperimentalForeignApi::class)
class IosPhotoDecoderTest {
    private val decoder = IosPhotoDecoder()
    private val written = mutableListOf<NSURL>()

    @AfterTest
    fun cleanUp() = written.forEach { NSFileManager.defaultManager.removeItemAtURL(it, error = null) }

    @Test
    fun aRotatedJpegComesOutUpright() {
        // Stored 80×40, red on the left, blue on the right; orientation 6 shows it turned 90° clockwise, so upright it
        // is 40×80 with the red half on top.
        val url = jpeg(80, 40, orientation = 6)
        val image = assertNotNull(decoder.decode(url.absoluteString!!, 1024))

        assertEquals(40 to 80, image.width to image.height)
        assertTrue(isRed(pixel(image, 20, 10)), "red on top")
        assertTrue(isBlue(pixel(image, 20, 70)), "blue below")
    }

    @Test
    fun theLongEdgeIsCappedAndNeverRaised() {
        val big = assertNotNull(decoder.decode(jpeg(2000, 1000).absoluteString!!, 1024))
        assertEquals(1024 to 512, big.width to big.height)

        val small = assertNotNull(decoder.decode(jpeg(300, 200).absoluteString!!, 1024))
        assertEquals(300 to 200, small.width to small.height)
    }

    @Test
    fun thePickersCopyIsDeletedOnceDecoded() {
        val url = jpeg(64, 64, inTmp = true)
        assertNotNull(decoder.decode(url.absoluteString!!, 1024))

        assertFalse(NSFileManager.defaultManager.fileExistsAtPath(url.path!!), "the tmp/ copy is gone")
    }

    @Test
    fun aFileThatIsntAPhotoIsNull() {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + "not-a-photo-" + NSUUID().UUIDString + ".jpg")
        written += url
        NSFileManager.defaultManager.createFileAtPath(url.path!!, contents = null, attributes = null)

        assertNull(decoder.decode(url.absoluteString!!, 1024))
        assertNull(decoder.decode("file:///nowhere/at/all.jpg", 1024))
    }

    @Test
    fun cropAndJpegKeepThePixels() {
        val image = assertNotNull(decoder.decode(jpeg(80, 40).absoluteString!!, 1024))
        val right = decoder.crop(image, IntRect(50, 5, 70, 35))
        assertEquals(20 to 30, right.width to right.height)
        assertTrue(isBlue(pixel(right, 10, 15)))

        val bytes = decoder.jpeg(right, 90)
        assertEquals(listOf(0xFF, 0xD8), bytes.take(2).map { it.toInt() and 0xFF }, "a JPEG")
    }

    @Test
    fun noFaceIsNoFaceWithinTheBudget() = runBlocking {
        val reported = mutableListOf<Throwable>()
        val faces = VisionFaceFinder { NonFatalReporter { reported += it } }
        val image = assertNotNull(decoder.decode(jpeg(400, 300).absoluteString!!, 1024))
        faces.warmUp()
        val started = TimeSource.Monotonic.markNow()

        assertEquals(FaceCheck.NO_FACE, faces.check(image))
        assertTrue(started.elapsedNow().inWholeMilliseconds < 1_500, "the 1 s budget, with a margin for the simulator")
        kotlinx.coroutines.delay(1_000)
        assertEquals(emptyList(), reported.map { "${it.message}: ${it.cause}" }, "Vision ran (warm-up and check): no face, not a failure")
    }

    /** Red on the left half and blue on the right, as a JPEG with the EXIF [orientation]. */
    private fun jpeg(width: Int, height: Int, orientation: Int = 1, inTmp: Boolean = false): NSURL {
        val bitmap = Bitmap().apply { allocN32Pixels(width, height, opaque = true) }
        Canvas(bitmap).apply {
            drawRect(Rect.makeWH(width / 2f, height.toFloat()), Paint().apply { color = RED })
            drawRect(Rect.makeXYWH(width / 2f, 0f, width / 2f, height.toFloat()), Paint().apply { color = BLUE })
        }
        val folder = if (inTmp) NSTemporaryDirectory() else NSTemporaryDirectory() + "decoder-test/"
        NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        val url = NSURL.fileURLWithPath(folder + "pick-" + NSUUID().UUIDString + ".jpg")
        written += url
        val image = assertNotNull(cgImageOf(bitmap.asComposeImageBitmap()))
        @Suppress("UNCHECKED_CAST")
        val cfUrl = CFBridgingRetain(url) as CFURLRef
        @Suppress("UNCHECKED_CAST")
        val type = CFBridgingRetain(UTTypeJPEG.identifier) as CFStringRef
        val destination = assertNotNull(CGImageDestinationCreateWithURL(cfUrl, type, 1u, null))
        val properties = CFDictionaryCreateMutable(null, 1, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        memScoped {
            val value = alloc<IntVar>().apply { this.value = orientation }
            val number = CFNumberCreate(null, kCFNumberIntType, value.ptr)
            CFDictionarySetValue(properties, kCGImagePropertyOrientation, number)
            CFRelease(number)
        }
        CGImageDestinationAddImage(destination, image, properties)
        assertTrue(CGImageDestinationFinalize(destination), "the JPEG was written")
        CFRelease(properties)
        CFRelease(destination)
        CFRelease(type)
        CFRelease(cfUrl)
        CGImageRelease(image)
        return url
    }

    private fun pixel(image: ImageBitmap, x: Int, y: Int): Int {
        val out = IntArray(1)
        image.readPixels(out, startX = x, startY = y, width = 1, height = 1)
        return out[0]
    }

    private fun isRed(argb: Int) = (argb shr 16 and 0xFF) > 200 && (argb and 0xFF) < 60

    private fun isBlue(argb: Int) = (argb and 0xFF) > 200 && (argb shr 16 and 0xFF) < 60

    private companion object {
        const val RED = 0xFFFF0000.toInt()
        const val BLUE = 0xFF0000FF.toInt()
    }
}
