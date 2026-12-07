package com.brewingbytes.gemmory.tools

import com.brewingbytes.gemmory.game.SoundCues
import com.brewingbytes.gemmory.game.SoundEvent
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The placing sounds both platforms play (T41; shared with iOS since T65): every take [SoundCues] names is under
 * composeApp's shared resources, nothing else is, and all are in the one format iOS's player nodes are connected with
 * (22050 Hz mono 16-bit PCM, `IosSounds`).
 */
class SoundFilesTest {
    private val folder = File("../composeApp/src/commonMain/composeResources/files")

    @Test
    fun everyTakeIsThereAndNothingElse() {
        val named = SoundEvent.entries.flatMap { event -> (0 until event.takes).map { SoundCues.file(event, it) } }.sorted()
        val present = folder.resolve("sounds").listFiles().orEmpty().filter { it.isFile }.map { "sounds/${it.name}" }.sorted()
        assertEquals(named, present)
    }

    @Test
    fun everyTakeIsMono16BitPcmAt22050() {
        for (file in folder.resolve("sounds").listFiles().orEmpty()) {
            val header = file.readBytes().copyOfRange(0, 36)
            fun u16(at: Int) = (header[at].toInt() and 0xff) or ((header[at + 1].toInt() and 0xff) shl 8)
            fun u32(at: Int) = u16(at) or (u16(at + 2) shl 16)
            assertEquals("RIFF WAVE", String(header, 0, 4) + " " + String(header, 8, 4), file.name)
            assertEquals(listOf(1, 1, 22050, 16), listOf(u16(20), u16(22), u32(24), u16(34)), "${file.name}: format, channels, rate, bits")
        }
    }
}
