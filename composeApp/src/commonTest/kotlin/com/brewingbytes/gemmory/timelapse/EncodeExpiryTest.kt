package com.brewingbytes.gemmory.timelapse

import com.brewingbytes.gemmory.converter.Lab
import com.brewingbytes.gemmory.converter.PaletteColor
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.sync.SyncLock
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.Volatile
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * [EncodeManager.expire] (eng D4, D22, OV-1a): iOS stops an encode in the background. A finished share keeps its
 * pending marker so the completion screen tells the player once; a progress share and a Cancel leave nothing to tell.
 * Common, so it runs on the JVM and on the iOS simulator; the rest of the lifecycle is androidApp's EncodeManagerTest.
 */
class EncodeExpiryTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ref = CanvasRef(CanvasKind.PHOTO, "photo-1")
    private val files = MemoryFiles()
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

    private class Job(ref: CanvasRef, pattern: Pattern, log: IntArray, frame: ShareFrame = ShareFrame.PLAYER) :
        EncodeJob<Job>(ref, pattern, log, "Harbour", watermark = true, frame) {
        override fun feed() = Job(ref, pattern, log, ShareFrame.FEED)

        override fun withWatermark(watermark: Boolean) = this
    }

    /** Holds every encode at frame 10 until [released]; the partial file exists from the first frame. */
    private inner class Held(private val partialOf: (EncodeTarget?) -> String) : EncodeBackend {
        override fun probe(target: EncodeTarget): String = "fake"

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

    private val manager = EncodeManager<Job>(
        files = files,
        scope = scope,
        backend = { _, partialOf -> Held(partialOf) },
        canvasExists = { true },
        reporter = object : NonFatalReporter {
            override fun report(error: Throwable) = Unit

            override fun setKey(key: String, value: String) = Unit
        },
        io = Dispatchers.Default,
        feedCuts = false,
    )

    @AfterTest
    fun tearDown() {
        released = true
        scope.cancel()
    }

    private suspend fun <T> real(block: suspend () -> T): T = withContext(Dispatchers.Default) { withTimeout(10_000) { block() } }

    private suspend fun startAndHold(job: Job) {
        manager.share(job)
        real { atGate.first { it } }
    }

    private suspend fun awaitStopped() = real { while (manager.isRunning(ref)) kotlinx.coroutines.yield() }

    private fun partials() = files.names(manager.dir).filter { it.endsWith(".partial") }

    @Test
    fun anExpiredShareTellsTheCompletionScreenOnce() = runTest {
        startAndHold(Job(ref, pattern, IntArray(12) { it }))
        assertTrue(files.isFile(manager.markerOf(ref)), "the marker is written while encoding")

        manager.expire(ref)
        assertEquals(EncodeState.Idle, manager.state(ref).value, "back to Share, no progress sheet")
        awaitStopped()
        assertEquals(emptyList(), partials(), "the partial video is deleted")
        assertTrue(files.isFile(manager.markerOf(ref)), "the marker stays for the notice")

        assertTrue(real { manager.takeKilledNotice(ref) }, "the notice shows on return")
        assertFalse(real { manager.takeKilledNotice(ref) }, "once")
    }

    @Test
    fun theNoticeWaitsForAnExpiredEncodeStillUnwinding() = runTest {
        startAndHold(Job(ref, pattern, IntArray(12) { it }))
        manager.expire(ref)
        // Straight away, while the encode may still be between frames.
        assertTrue(real { manager.takeKilledNotice(ref) })
    }

    @Test
    fun anExpiredProgressShareClosesWithNoMessage() = runTest {
        startAndHold(Job(ref, pattern, IntArray(6) { it }))
        assertTrue(files.isFile(manager.progressMarkerOf(ref)))

        manager.expire(ref)
        awaitStopped()
        assertFalse(files.isFile(manager.progressMarkerOf(ref)), "a progress share's marker goes")
        assertFalse(real { manager.takeKilledNotice(ref) })
    }

    @Test
    fun aCancelLeavesNoNotice() = runTest {
        startAndHold(Job(ref, pattern, IntArray(12) { it }))
        manager.cancel(ref)
        awaitStopped()
        assertFalse(files.isFile(manager.markerOf(ref)))
        assertFalse(real { manager.takeKilledNotice(ref) })
    }

    @Test
    fun expiringWithNothingRunningDoesNothing() = runTest {
        manager.expire(ref)
        assertEquals(EncodeState.Idle, manager.state(ref).value)
        assertFalse(real { manager.takeKilledNotice(ref) })
    }

    @Test
    fun aShareAfterExpiryMakesTheVideo() = runTest {
        startAndHold(Job(ref, pattern, IntArray(12) { it }))
        manager.expire(ref)
        awaitStopped()
        atGate.value = false
        released = true
        manager.share(Job(ref, pattern, IntArray(12) { it }))
        val video = real { manager.state(ref).first { it is EncodeState.Video } }
        assertIs<EncodeState.Video>(video)
        assertTrue(files.isFile(video.path))
        awaitStopped()
        assertFalse(files.isFile(manager.markerOf(ref)), "a finished encode clears the marker")
    }
}

/** [EncodeFiles] in memory: a set of file paths. */
private class MemoryFiles : EncodeFiles {
    private val lock = SyncLock()
    private val paths = HashSet<String>()

    override val root = "/cache"

    override fun names(dir: String) = lock.locked { paths.filter { it.substringBeforeLast('/') == dir }.map { it.substringAfterLast('/') } }

    override fun isFile(path: String) = lock.locked { path in paths }

    override fun delete(path: String) {
        lock.locked { paths.remove(path) }
    }

    override fun rename(from: String, to: String) = lock.locked { paths.remove(from) && paths.add(to) || to in paths }

    override fun mkdirs(dir: String) = Unit

    override fun createNew(path: String) {
        lock.locked { paths.add(path) }
    }
}
