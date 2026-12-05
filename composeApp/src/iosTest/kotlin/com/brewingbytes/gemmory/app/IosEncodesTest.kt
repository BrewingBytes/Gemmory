package com.brewingbytes.gemmory.app

import com.brewingbytes.gemmory.converter.Lab
import com.brewingbytes.gemmory.converter.PaletteColor
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import com.brewingbytes.gemmory.timelapse.EncodeBackend
import com.brewingbytes.gemmory.timelapse.EncodeManager
import com.brewingbytes.gemmory.timelapse.EncodeState
import com.brewingbytes.gemmory.timelapse.EncodeTarget
import com.brewingbytes.gemmory.timelapse.FramePlan
import com.brewingbytes.gemmory.timelapse.IosEncodeRequest
import com.brewingbytes.gemmory.timelapse.NsEncodeFiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * [IosEncodes] and the Swift shell's background (design D4, eng D22): background time is held while an encode runs
 * and let go after; when it runs out the encode stops and the completion says so once; a Cancel on iOS 26's card is
 * a Cancel, with nothing to tell.
 */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
class IosEncodesTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val root = NSTemporaryDirectory() + "encodes-" + NSUUID().UUIDString
    private val ref = CanvasRef(CanvasKind.PHOTO, "photo-1")
    private val atGate = MutableStateFlow(false)

    @Volatile
    private var released = false

    private val pattern = Pattern(
        width = 4,
        height = 3,
        palette = listOf(
            PaletteColor(1, 0xFF102030.toInt(), Lab(12.0, 1.0, -9.0)),
            PaletteColor(2, 0xFFE0D0C0.toInt(), Lab(85.0, 1.5, 5.0)),
        ),
        cells = IntArray(12) { it % 2 },
    )

    /** Called from the encodes' threads while the test reads it, so the calls are an immutable list swapped whole. */
    private class Shell : BackgroundEncodes {
        private val log = MutableStateFlow(emptyList<String>())
        val calls: List<String> get() = log.value
        @Volatile var expire: (() -> Unit)? = null
        @Volatile var cancel: (() -> Unit)? = null

        override fun continuesInBackground() = true

        override fun began(title: String, subtitle: String, onExpired: () -> Unit, onCancelled: () -> Unit) {
            log.update { it + "began $title / $subtitle" }
            expire = onExpired
            cancel = onCancelled
        }

        override fun progress(fraction: Double) = Unit

        override fun ended(finished: Boolean) {
            log.update { it + "ended $finished" }
        }
    }

    /** Holds the encode at frame 10 until [released]. */
    private inner class Held(private val files: NsEncodeFiles, private val partialOf: (EncodeTarget?) -> String) : EncodeBackend {
        override fun probe(target: EncodeTarget) = "fake"

        override fun encode(target: EncodeTarget, codec: String, onFrame: (Int, Int) -> Unit, checkCancelled: () -> Unit) {
            files.createNew(partialOf(target))
            for (frame in 1..FramePlan.TOTAL_FRAMES) {
                if (frame == 10) {
                    atGate.value = true
                    while (!released) checkCancelled()
                }
                checkCancelled()
                onFrame(frame, FramePlan.TOTAL_FRAMES)
            }
        }

        override fun renderPicture() = files.createNew(partialOf(null))

        override fun discard(target: EncodeTarget?) = files.delete(partialOf(target))

        override fun isDiskFull(error: Throwable) = false

        override fun freeBytes() = Long.MAX_VALUE
    }

    private val shell = Shell()
    private val files = NsEncodeFiles(root)
    private val encodes = IosEncodes(
        manager = EncodeManager<IosEncodeRequest>(
            files = files,
            scope = scope,
            backend = { _, partialOf -> Held(files, partialOf) },
            canvasExists = { true },
            reporter = object : NonFatalReporter {
                override fun report(error: Throwable) = Unit

                override fun setKey(key: String, value: String) = Unit
            },
            io = Dispatchers.Default,
            feedCuts = false,
        ),
        background = shell,
        sourceOf = { null },
        scope = scope,
        title = { "Making your video" },
    )

    @AfterTest
    fun tearDown() {
        released = true
        scope.cancel()
        NSFileManager.defaultManager.removeItemAtPath(root, null)
    }

    private suspend fun <T> real(block: suspend () -> T): T = withContext(Dispatchers.Default) { withTimeout(20_000) { block() } }

    private suspend fun shareAndHold() {
        encodes.share(ref, pattern, IntArray(12) { it }, "Harbour", watermark = true)
        real { atGate.first { it } }
        real { while (shell.calls.isEmpty()) yield() }
    }

    private suspend fun awaitEnded() = real { while (shell.calls.none { it.startsWith("ended") }) yield() }

    @Test
    fun backgroundTimeIsHeldWhileAnEncodeRunsAndLetGoWhenItFinishes() = runTest {
        shareAndHold()
        assertEquals(listOf("began Making your video / Harbour"), shell.calls, "the card's title and the picture's")
        released = true
        real { encodes.state(ref).first { it is EncodeState.Video } }
        awaitEnded()
        assertEquals("ended true", shell.calls.last())
    }

    @Test
    fun timeRunningOutStopsTheEncodeAndTheCompletionSaysSoOnce() = runTest {
        shareAndHold()
        shell.expire!!()
        assertEquals(EncodeState.Idle, encodes.state(ref).value)
        awaitEnded()
        assertEquals("ended false", shell.calls.last())
        assertTrue(real { encodes.takeKilledNotice(ref) })
        assertFalse(real { encodes.takeKilledNotice(ref) })
    }

    @Test
    fun aCancelOnTheCardIsACancel() = runTest {
        shareAndHold()
        shell.cancel!!()
        awaitEnded()
        assertIs<EncodeState.Idle>(encodes.state(ref).value)
        assertFalse(real { encodes.takeKilledNotice(ref) }, "nothing to tell after a Cancel")
    }
}
