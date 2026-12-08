package com.brewingbytes.gemmory.telemetry

import kotlin.test.Test
import kotlin.test.assertEquals

/** The scrub runs on both platforms (T65): Kotlin/Native's regex engine must treat the look-behind like the JVM's. */
class RedactionTest {
    @Test
    fun pathsAndUrisAreScrubbed() {
        assertEquals("open <path> failed", Redaction.scrub("open /data/user/0/com.brewingbytes.gemmory/files/canvases/photo/1.grid failed"))
        assertEquals(
            "read <path>",
            Redaction.scrub("read /var/mobile/Containers/Data/Application/0A1B/Library/Application%20Support/canvases/photo/x.grid"),
        )
        assertEquals("decode <uri> failed", Redaction.scrub("decode content://media/external/images/12 failed"))
        assertEquals("open <uri>", Redaction.scrub("open file:///private/var/mobile/tmp/pick-1.heic"))
    }

    @Test
    fun wordsAndBundledIdsStay() {
        listOf("BUNDLED/starter", "size 48x64", "http status 503", "a/b", "ratio 3/4").forEach { kept ->
            assertEquals(kept, Redaction.scrub(kept))
        }
    }
}
