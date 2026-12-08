package com.brewingbytes.gemmory.copy

import androidx.compose.runtime.staticCompositionLocalOf
import com.brewingbytes.gemmory.compose.res.Res
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * The app's copy in one language for shared code (iOS Stage 1c, T64; eng D23 / OV-6 option B): every word by its name
 * in `composeResources/files/strings/values[-xx]/strings.xml`, read by [StringsXml] on both platforms, so a shared
 * screen says the same thing on Android and iOS. Synchronous: it is loaded once per language ([load], [preload]) and
 * then only looked up. Numbers and weekdays come from [LocaleFormats] in the same language, never the phone's.
 *
 * Android code outside shared UI keeps reading `R.string` through `Strings`, from the same files.
 */
class Words(
    /** The resolved copy: every name with the text this platform shows. */
    val xml: StringsXml,
    private val formats: LocaleFormats,
) {
    /** The language tag shown ("en", "pt-BR"). */
    val tag: String get() = xml.tag

    /** The string [name] with [args] put in. */
    fun text(name: String, vararg args: Any): String = xml.text(name, *args)

    /** The plural [name] for [count] by this language's rules, with [args] put in. */
    fun plural(name: String, count: Int, vararg args: Any): String = xml.plural(name, count, *args)

    /** Whole numbers grouped for this language: "4,812". */
    fun number(value: Int): String = formats.integer(value)

    /** An epoch day's weekday in full: "Tuesday". */
    fun weekday(epochDay: Long): String = formats.weekday(epochDay)

    /** "13 Oct" in this language ([LocaleFormats.dayMonth]). */
    fun dayMonth(epochMillis: Long): String = formats.dayMonth(epochMillis)

    /** [text] with its first letter lowered by this language's rules, for words that start a sentence on screen. */
    fun lowercaseFirst(text: String): String = formats.lowercaseFirst(text)

    /** [text] with its first letter raised by this language's rules, for a phrase that starts a sentence. */
    fun titlecaseFirst(text: String): String = formats.titlecaseFirst(text)

    companion object {
        /** Where the language folders live under `composeResources/files/`. */
        const val FOLDER = "strings"

        /**
         * iOS's own wording (design system → iOS → Store names, F9; App Store Review Guideline 2.3.10): the same names
         * as [FOLDER] with the store-neutral or App Store text, in every language, read over the shared copy on iOS
         * only. Android's aapt reads [FOLDER] as res and never this folder.
         */
        const val IOS_FOLDER = "strings-ios"

        /** The file of [tag] under `composeResources/files/`, in [folder]. */
        fun path(tag: String, folder: String = FOLDER): String = "$folder/${StringsXml.folderOf(tag)}/strings.xml"

        /**
         * [tag]'s words over English, as Android falls back to `values/`; [read] returns a file under
         * `composeResources/files/` by its [path]. Android reads them synchronously from its assets. With [overlay]
         * (iOS: [IOS_FOLDER]), that folder's [tag] over its English wins over both: a platform's wording comes before
         * the language's shared one.
         */
        fun load(tag: String, overlay: String? = null, read: (path: String) -> String): Words {
            fun copy(folder: String): StringsXml {
                val base = StringsXml.parse("en", read(path("en", folder)))
                return if (tag == "en") base else StringsXml.parse(tag, read(path(tag, folder))).over(base)
            }
            val shared = copy(FOLDER)
            return Words(if (overlay == null) shared else copy(overlay).over(shared), LocaleFormats(tag))
        }

        /**
         * [load] through Compose resources, for a shell that can't read them synchronously (iOS): at startup and on a
         * language change, before the first frame that shows words (eng D23).
         */
        @OptIn(ExperimentalResourceApi::class)
        suspend fun preload(tag: String, overlay: String? = null): Words {
            val files = mutableMapOf<String, String>()
            for (folder in listOfNotNull(FOLDER, overlay)) {
                for (t in setOf("en", tag)) files[path(t, folder)] = Res.readBytes("files/${path(t, folder)}").decodeToString()
            }
            return load(tag, overlay) { files.getValue(it) }
        }
    }
}

/**
 * The [Words] of the language the app shows, provided by `GemmoryTheme`: shared screens read their copy here. A
 * composable outside the theme fails at once instead of showing another language.
 */
val LocalWords = staticCompositionLocalOf<Words> { error("No Words: GemmoryTheme provides LocalWords") }
