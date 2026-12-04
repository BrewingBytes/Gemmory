package com.brewingbytes.gemmory.photo

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntRect
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryGetValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFNumberGetValue
import platform.CoreFoundation.CFNumberRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFURLRef
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGBitmapContextGetBytesPerRow
import platform.CoreGraphics.CGBitmapContextGetData
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Little
import platform.CoreGraphics.kCGColorSpaceSRGB
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.ImageIO.CGImageSourceCopyPropertiesAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithURL
import platform.ImageIO.kCGImagePropertyPixelHeight
import platform.ImageIO.kCGImagePropertyPixelWidth
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceShouldCacheImmediately
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize
import platform.posix.memcpy
import kotlin.math.max
import kotlin.math.min

/**
 * The photo flow's [PhotoDecoder] on iOS (Stage 2, T65): `CGImageSource` decodes the picker's copy straight to at most
 * the asked long edge with the EXIF orientation applied (its thumbnail path, never the full photo), drawn into sRGB.
 * Crop and JPEG are Skia's, like the rest of the iOS drawing. The picker's copy in `tmp/` is deleted as soon as it's
 * decoded (gemmory-ios.md, the iOS photo-derived locations); the launch sweep takes any left behind.
 */
@OptIn(ExperimentalForeignApi::class)
class IosPhotoDecoder : PhotoDecoder {
    override fun decode(uri: String, maxEdgePx: Int): ImageBitmap? {
        val url = NSURL.URLWithString(uri) ?: return null
        try {
            val image = thumbnail(url, maxEdgePx) ?: return null
            try {
                return bitmapOf(image)
            } finally {
                CGImageRelease(image)
            }
        } finally {
            if (isPickersCopy(url)) NSFileManager.defaultManager.removeItemAtURL(url, error = null)
        }
    }

    override fun crop(image: ImageBitmap, rect: IntRect): ImageBitmap {
        val info = ImageInfo(rect.width, rect.height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
        val bytes = image.asSkiaBitmap().readPixels(info, rect.width * 4, rect.left, rect.top)
            ?: error("couldn't read a ${rect.width}x${rect.height} crop")
        return Image.makeRaster(info, bytes, rect.width * 4).toComposeImageBitmap()
    }

    override fun jpeg(image: ImageBitmap, quality: Int): ByteArray {
        val skia = Image.makeFromBitmap(image.asSkiaBitmap())
        try {
            return skia.encodeToData(EncodedImageFormat.JPEG, quality)?.bytes ?: error("couldn't encode a JPEG")
        } finally {
            skia.close()
        }
    }

    private companion object {
        /** A `pick-*` file right in `tmp/`: the picker's copy ([IosPhotoPicker]), never a file the player keeps. */
        fun isPickersCopy(url: NSURL): Boolean {
            val name = url.lastPathComponent ?: return false
            return url.isFileURL() && name.startsWith("pick-") && url.path == NSTemporaryDirectory().trimEnd('/') + "/" + name
        }

        /** The image at [url], upright, at most [maxEdgePx] on its long edge and never scaled up. Null if it can't be read. */
        fun thumbnail(url: NSURL, maxEdgePx: Int): CGImageRef? {
            @Suppress("UNCHECKED_CAST")
            val cfUrl = CFBridgingRetain(url) as CFURLRef
            val source = CGImageSourceCreateWithURL(cfUrl, null)
            CFRelease(cfUrl)
            source ?: return null
            try {
                val longEdge = longEdge(source) ?: return null
                val options = CFDictionaryCreateMutable(null, 4, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
                try {
                    CFDictionarySetValue(options, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
                    CFDictionarySetValue(options, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
                    CFDictionarySetValue(options, kCGImageSourceShouldCacheImmediately, kCFBooleanTrue)
                    val edge = cfNumber(min(maxEdgePx, longEdge))
                    CFDictionarySetValue(options, kCGImageSourceThumbnailMaxPixelSize, edge)
                    CFRelease(edge)
                    return CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
                } finally {
                    CFRelease(options)
                }
            } finally {
                CFRelease(source)
            }
        }

        /** The stored long edge; the orientation only swaps the sides, so it is the upright one's too. */
        fun longEdge(source: platform.ImageIO.CGImageSourceRef): Int? {
            val properties = CGImageSourceCopyPropertiesAtIndex(source, 0u, null) ?: return null
            try {
                val width = intOf(properties, kCGImagePropertyPixelWidth) ?: return null
                val height = intOf(properties, kCGImagePropertyPixelHeight) ?: return null
                return max(width, height).takeIf { it > 0 }
            } finally {
                CFRelease(properties)
            }
        }

        fun intOf(dictionary: CFDictionaryRef, key: CPointer<*>?): Int? = memScoped {
            @Suppress("UNCHECKED_CAST")
            val number = CFDictionaryGetValue(dictionary, key) as CFNumberRef? ?: return null
            val out = alloc<IntVar>()
            if (CFNumberGetValue(number, kCFNumberIntType, out.ptr)) out.value else null
        }

        fun cfNumber(value: Int): CFNumberRef = memScoped {
            val boxed = alloc<IntVar>().apply { this.value = value }
            CFNumberCreate(null, kCFNumberIntType, boxed.ptr) ?: error("CFNumberCreate failed")
        }

        /** [image] drawn into an sRGB BGRA bitmap (Skia's N32 on iOS), so the converter reads plain sRGB pixels. */
        fun bitmapOf(image: CGImageRef): ImageBitmap? {
            val width = CGImageGetWidth(image).toInt()
            val height = CGImageGetHeight(image).toInt()
            if (width <= 0 || height <= 0) return null
            val bytes = ByteArray(width * height * 4)
            val colorSpace = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
            try {
                bytes.usePinned { pinned ->
                    val context = CGBitmapContextCreate(
                        pinned.addressOf(0), width.toULong(), height.toULong(), 8u, (width * 4).toULong(), colorSpace,
                        CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little,
                    ) ?: return null
                    CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
                    CGContextRelease(context)
                }
            } finally {
                CGColorSpaceRelease(colorSpace)
            }
            val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
            return Image.makeRaster(info, bytes, width * 4).toComposeImageBitmap()
        }
    }
}

/** [bitmap] as a `CGImage` (Vision's input). The caller releases it. */
@OptIn(ExperimentalForeignApi::class)
internal fun cgImageOf(bitmap: ImageBitmap): CGImageRef? {
    val width = bitmap.width
    val height = bitmap.height
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.PREMUL)
    val bytes = bitmap.asSkiaBitmap().readPixels(info, width * 4, 0, 0) ?: return null
    val colorSpace = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    // The context owns its memory, so the image never points into a Kotlin array that has been unpinned.
    val context = CGBitmapContextCreate(
        null, width.toULong(), height.toULong(), 8u, (width * 4).toULong(), colorSpace,
        CGImageAlphaInfo.kCGImageAlphaPremultipliedFirst.value or kCGBitmapByteOrder32Little,
    )
    CGColorSpaceRelease(colorSpace)
    context ?: return null
    try {
        val data = CGBitmapContextGetData(context) ?: return null
        if (CGBitmapContextGetBytesPerRow(context).toInt() != width * 4) return null
        bytes.usePinned { memcpy(data, it.addressOf(0), bytes.size.toULong()) }
        return CGBitmapContextCreateImage(context)
    } finally {
        CGContextRelease(context)
    }
}
