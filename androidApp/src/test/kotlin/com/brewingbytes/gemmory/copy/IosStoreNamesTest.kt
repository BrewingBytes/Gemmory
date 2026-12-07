package com.brewingbytes.gemmory.copy

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * App Store Review Guideline 2.3.10 (design system → iOS → Store names, F9): no word iOS shows names another platform.
 * Every string and plural of every language, resolved through the iOS resolver ([Words.load] with
 * [Words.IOS_FOLDER], as `IosServices.loadWords` reads them), is free of the store names below; the iOS folder holds
 * only names the shared copy has, in every language, with the same arguments.
 */
class IosStoreNamesTest {
    private val shared = XmlStrings.STRINGS
    private val ios = File(shared.parentFile, Words.IOS_FOLDER)
    private val folders = shared.listFiles { f -> File(f, "strings.xml").isFile }!!.map { it.name }.sorted()

    private fun iosWords(folder: String): Words =
        Words.load(StringsXml.tagOf(folder), Words.IOS_FOLDER) { path -> File(shared.parentFile, path).readText() }

    private fun variants(folder: String): StringsXml = StringsXml.parse(StringsXml.tagOf(folder), File(ios, "$folder/strings.xml").readText())

    @Test
    fun noStringIosShowsNamesAnotherStore() {
        val found = folders.flatMap { folder ->
            val xml = iosWords(folder).xml
            val texts = xml.strings.entries.map { it.key to it.value } +
                xml.plurals.flatMap { (name, items) -> items.map { (q, text) -> "$name[$q]" to text } }
            texts.filter { (_, text) -> STORE_NAMES.any { it.containsMatchIn(text) } }.map { (name, text) -> "$folder/$name: $text" }
        }
        assertEquals(emptyList(), found, "name the App Store or nothing on iOS: add an iOS variant in ${Words.IOS_FOLDER}")
    }

    @Test
    fun everyLanguageHasEveryIosVariantWithTheSharedArguments() {
        assertEquals(folders, ios.listFiles { f -> File(f, "strings.xml").isFile }!!.map { it.name }.sorted(), "one iOS file per language")
        val names = variants("values").strings.keys
        assertTrue(names.isNotEmpty())
        val english = StringsXml.parse("en", File(shared, "values/strings.xml").readText())
        for (folder in folders) {
            val own = variants(folder)
            assertEquals(names, own.strings.keys, "$folder: the same iOS names as English")
            assertTrue(own.plurals.isEmpty(), "$folder: no iOS plurals yet")
            for (name in names) {
                assertTrue(name in english.strings, "$name: an iOS variant of a name the shared copy doesn't have")
                assertEquals(ARGUMENT.findAll(english.text(name)).map { it.value }.toSet(), ARGUMENT.findAll(own.text(name)).map { it.value }.toSet(), "$folder/$name arguments")
            }
        }
    }

    @Test
    fun iosReadsItsWordingAndAndroidTheSharedOne() {
        val android = XmlStrings().words
        val iphone = iosWords("values")
        assertEquals("Searching Play Store", android.text("where_found_play_search"))
        assertEquals("Searching the App Store", iphone.text("where_found_play_search"))
        assertEquals("Game Center", iphone.text("achievements_value"))
        // A name iOS doesn't override reads the same on both.
        assertEquals(android.text("photo_getting"), iphone.text("photo_getting"))
        // A language's own iOS wording wins over its shared one.
        assertEquals("Suche im App Store", iosWords("values-de").text("where_found_play_search"))
    }

    private companion object {
        /** Case-insensitive, whole words, as App Review reads them; "Play" alone (the verb) is fine. */
        val STORE_NAMES = listOf("Google Play", "Play Store", "Play Games", "Android").map { Regex("\\b$it\\b", RegexOption.IGNORE_CASE) } +
            // The translated forms the shared copy uses ("Play Spiele", "Gry Play", "Play Áruház", "Playストア").
            Regex("\\bPlay (Spiele|Juegos|Jeux|Játékok|Giochi|Jocuri|Oyunlar|Игри|ゲーム|Áruház)", RegexOption.IGNORE_CASE) +
            Regex("\\bGry Play\\b|\\bGrami Play\\b|Playストア", RegexOption.IGNORE_CASE)

        val ARGUMENT = Regex("%(\\d+\\$)?[sd]")
    }
}
