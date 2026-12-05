package com.brewingbytes.gemmory.timelapse

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.brewingbytes.gemmory.copy.Messages
import com.brewingbytes.gemmory.copy.Words
import com.brewingbytes.gemmory.render.ArtAssets
import com.brewingbytes.gemmory.render.DrawnWords
import com.brewingbytes.gemmory.render.Face
import com.brewingbytes.gemmory.render.Faces
import com.brewingbytes.gemmory.render.LineMetrics
import com.brewingbytes.gemmory.ui.AppFonts
import com.brewingbytes.gemmory.ui.appFont
import com.brewingbytes.gemmory.ui.fontFile
import org.jetbrains.skia.Data
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Typeface
import platform.Foundation.NSLock
import kotlin.math.ceil
import kotlin.math.floor

/**
 * What the shared time-lapse frame draws with on iOS (Stage 2, T65): the faces of the app's language as Android's
 * `AppArtAssets` picks them (Latin body text at Figtree's default instance, 300), each face's metrics from Skia, the
 * `frame_*` words and the app icon. No store badge and no store name until the App Store's in Stage 5 (CEO D13): the
 * end card is re-centered without the badge (design F10), and the feed cut's lockup reads "Gemmory" over the tagline.
 */
class IosArtAssets(words: Words, private val icon: () -> ImageBitmap?) : ArtAssets {
    override val language: String = words.tag.substringBefore('-')
    private val fonts = AppFonts.forLanguage(language)

    override val numbers = FontFamily(appFont(AppFonts.MONO, FontWeight(AppFonts.MONO.weight)))

    override val faces = Faces(
        display = face(fonts.display),
        body = if (fonts == AppFonts.LATIN) face(fonts.body.copy(weight = LATIN_BODY_DEFAULT)) else face(fonts.body),
        bodyStrong = face(fonts.bodyStrong),
        bodyBold = face(fonts.bodyStrong.copy(weight = LOCKUP_WEIGHT)),
    )

    override val words = DrawnWords(
        appName = words.text("app_name"),
        appLine = words.text("frame_app_line"),
        tagline = words.text("frame_tagline"),
        watermark = words.text("frame_watermark"),
        before = words.text("frame_before"),
        after = words.text("frame_after"),
        soFar = words.text("frame_so_far"),
        // Store-neutral (Guideline 2.3.10, design F9): the lockup's second line is the tagline, with no bold store name.
        clipStore = "",
        clipFree = words.text("frame_tagline"),
        clipPromise = words.text("frame_clip_promise"),
        progress = { Messages.progress(words, it) },
    )

    override val appIcon: ImageBitmap? by lazy { icon() }
    override val playBadge: ImageBitmap? = null

    private fun face(face: AppFonts.Face): Face =
        Face(FontFamily(appFont(face, FontWeight(face.weight))), FontWeight(face.weight), metricsOf("${face.file}.ttf"))

    private companion object {
        /** Figtree's default instance, which Android's frame draws Latin body text at. */
        const val LATIN_BODY_DEFAULT = 300

        /** The lockup's bold line on Android ("Google Play", Figtree 700). */
        const val LOCKUP_WEIGHT = 700

        /** Encodes make their assets on the IO threads; the cache is shared under [lock]. */
        private val typefaces = HashMap<String, Typeface>()
        private val lock = NSLock()

        /**
         * The file's vertical metrics at a size, as Skia reports them (the font's hhea ascender, descender and line
         * gap, and its bounds): what Android's `Paint` reports for the same file, which the frame's lines follow.
         */
        fun metricsOf(file: String): (Float) -> LineMetrics {
            lock.lock()
            val typeface = try {
                typefaces.getOrPut(file) {
                    FontMgr.default.makeFromData(Data.makeFromBytes(fontFile(file))) ?: error("Skia can't read $file")
                }
            } finally {
                lock.unlock()
            }
            return { size ->
                val m = Font(typeface, size).metrics
                LineMetrics(m.ascent, m.descent, m.leading, floor(m.top).toInt(), ceil(m.bottom).toInt())
            }
        }
    }
}
