package com.brewingbytes.gemmory.telemetry

import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The iOS app's own privacy manifest (T65, Stage 2) against docs/play-compliance.md's App Privacy table: exactly the
 * Stage 2 rows (Crashlytics always on, Firebase Analytics under consent), no tracking before the ads (Stage 3), and the
 * required-reason APIs our statically linked Kotlin calls, each with its reason. Stage 3 widens it on purpose: change
 * this test with the table.
 */
class PrivacyManifestTest {
    private val manifest = File("../iosApp/iosApp/PrivacyInfo.xcprivacy")
    private val root: Element by lazy {
        val factory = DocumentBuilderFactory.newInstance().apply {
            // The plist DTD isn't fetched: a test makes no network call.
            setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        }
        factory.newDocumentBuilder().parse(manifest).documentElement.child("dict")
    }

    private data class Collected(val linked: Boolean, val tracking: Boolean, val purposes: Set<String>)

    @Test
    fun noTrackingBeforeTheAds() {
        assertEquals(false, root.dict()["NSPrivacyTracking"])
        assertEquals(emptyList<Any?>(), root.dict()["NSPrivacyTrackingDomains"], "the ad SDKs declare their own (play-compliance.md)")
    }

    @Test
    fun collectedDataIsTheStageTwoRowsOfTheAppPrivacyTable() {
        @Suppress("UNCHECKED_CAST") // A plist array of dicts.
        val types = (root.dict()["NSPrivacyCollectedDataTypes"] as List<Map<String, Any?>>).associate {
            @Suppress("UNCHECKED_CAST")
            val purposes = (it["NSPrivacyCollectedDataTypePurposes"] as List<String>).toSet()
            (it["NSPrivacyCollectedDataType"] as String).removePrefix(TYPE) to
                Collected(it["NSPrivacyCollectedDataTypeLinked"] as Boolean, it["NSPrivacyCollectedDataTypeTracking"] as Boolean, purposes)
        }
        val diagnostics = Collected(linked = false, tracking = false, setOf("${PURPOSE}AppFunctionality", "${PURPOSE}Analytics"))
        assertEquals(
            mapOf(
                "CrashData" to diagnostics,
                "PerformanceData" to diagnostics,
                "OtherDiagnosticData" to diagnostics,
                "ProductInteraction" to Collected(linked = false, tracking = false, setOf("${PURPOSE}Analytics")),
                "DeviceID" to Collected(linked = true, tracking = false, setOf("${PURPOSE}Analytics", "${PURPOSE}AppFunctionality")),
                "CoarseLocation" to Collected(linked = true, tracking = false, setOf("${PURPOSE}Analytics")),
            ),
            types,
        )
    }

    /**
     * From the linked app's symbols (`nm -u`, 2026-12-14): `stat`/`fstat`, `NSUserDefaults` and the volume capacity key.
     * No boot time: Kotlin/Native's clock is `clock_gettime_nsec_np`, which isn't a required-reason API, and the archive's
     * `mach_absolute_time` is stripped at link.
     */
    @Test
    fun everyRequiredReasonApiHasItsReason() {
        @Suppress("UNCHECKED_CAST")
        val apis = (root.dict()["NSPrivacyAccessedAPITypes"] as List<Map<String, Any?>>).associate {
            (it["NSPrivacyAccessedAPIType"] as String).removePrefix(API) to it["NSPrivacyAccessedAPITypeReasons"]
        }
        assertEquals(
            mapOf(
                // DefaultsStore: the app's own settings.
                "UserDefaults" to listOf("CA92.1"),
                // stat/fstat in IosFileStore and the runtime, inside the app's container.
                "FileTimestamp" to listOf("C617.1"),
                // IosVideoEncoder's free-space check before writing a video.
                "DiskSpace" to listOf("E174.1"),
            ),
            apis,
        )
    }

    @Test
    fun theAppBundlesIt() {
        val project = File("../iosApp/iosApp.xcodeproj/project.pbxproj").readText()
        assertTrue("PrivacyInfo.xcprivacy in Resources */," in project, "the manifest is in the app target's Resources phase")
    }

    private fun Element.child(name: String): Element =
        (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().first { it.tagName == name }

    private fun Element.elements(): List<Element> = (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>()

    /** A plist `<dict>` as a map: keys to values read by [value]. */
    private fun Element.dict(): Map<String, Any?> = elements().chunked(2).associate { (k, v) -> k.textContent to value(v) }

    private fun value(e: Element): Any? = when (e.tagName) {
        "true" -> true
        "false" -> false
        "string" -> e.textContent
        "array" -> e.elements().map(::value)
        "dict" -> e.dict()
        else -> error("unexpected plist element ${e.tagName}")
    }

    private companion object {
        const val TYPE = "NSPrivacyCollectedDataType"
        const val PURPOSE = "NSPrivacyCollectedDataTypePurpose"
        const val API = "NSPrivacyAccessedAPICategory"
    }
}
