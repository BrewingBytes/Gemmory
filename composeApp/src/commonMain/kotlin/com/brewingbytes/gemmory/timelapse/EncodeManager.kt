package com.brewingbytes.gemmory.timelapse

import com.brewingbytes.gemmory.share.EncodeCanceller
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.sync.SyncLock
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import com.brewingbytes.gemmory.telemetry.reportLabel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeSource

/** Non-fatal for one failed attempt (eng E1): canvas kind, target, codec, stage and the error, never paths or titles. */
class TimelapseAttemptException(ref: CanvasRef, failure: AttemptFailure) : Exception(
    "time-lapse ${ref.reportLabel} target=${failure.target ?: "picture"} codec=${failure.codec} stage=${failure.stage}",
    failure.error,
)

/** Non-fatal for an encode that failed outside the fallback chain. */
class TimelapseException(ref: CanvasRef, cause: Throwable) : Exception("time-lapse ${ref.reportLabel} failed", cause)

private val monotonic = TimeSource.Monotonic.markNow()

/**
 * App-scoped time-lapse encodes (eng D2, E4d, E7, re-check R-X1 and finding 3), common since iOS Stage 2 (T65). An
 * encode starts on Share tap, runs one at a time per canvas, keeps going while the process lives (no foreground
 * service, design D8), and can be cancelled. Finished MP4s are cached in the cache folder's `timelapse/` under
 * [EncodeJob.key] and the frames' language, so a re-share is instant; the cache is never backed up and the files only
 * leave the phone through the player's own share.
 *
 * While an encode runs, `encode-<canvasId>.pending` exists in the cache folder. If the process dies mid-encode the
 * marker stays: the next start deletes the partial MP4s, and [takeKilledNotice] tells that canvas's completion screen
 * once. On iOS the process usually survives the background, and [expire] takes the same path when the system stops
 * the encode there (eng D4, D22).
 *
 * A progress share (#36) runs the same way, keyed apart ([EncodeJob.key]). Its marker is
 * `encode-<canvasId>.progress.pending` and the next start just deletes it: the canvas has no completion screen to
 * tell, and Share progress starts over anyway. A placement stops it ([onPlaced]), since the video would be out of date.
 *
 * A finished non-VIP share also makes the feed cut (T51) after the video, under the same marker and Cancel, the bar
 * counting both. The feed cut is a video or nothing: when it can't be made the share goes ahead with the video alone,
 * reported as a non-fatal.
 */
class EncodeManager<R : EncodeJob<R>>(
    private val files: EncodeFiles,
    private val scope: CoroutineScope,
    private val backend: (R, (EncodeTarget?) -> String) -> EncodeBackend,
    private val canvasExists: (CanvasRef) -> Boolean,
    private val reporter: NonFatalReporter = NonFatalReporter.Logcat,
    private val analytics: Analytics = Analytics.None,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val log: (String) -> Unit = {},
    private val nowNanos: () -> Long = { monotonic.elapsedNow().inWholeNanoseconds },
    /** The language the frames' words are drawn in (T48): part of a cached file's name, so a switch never reuses one. */
    private val language: () -> String = { "en" },
    /** Finished non-VIP shares also make the feed cut (T51); off only in tests that look at the video alone. */
    private val feedCuts: Boolean = true,
) : EncodeCanceller {
    /** The folder the videos and partial files are in. */
    val dir = "${files.root}/$DIR"
    private val lock = SyncLock()
    private val jobs = HashMap<CanvasRef, Job>()
    private val states = HashMap<CanvasRef, MutableStateFlow<EncodeState>>()

    /** Jobs stopped by [expire]: they keep their pending marker. */
    private val expired = HashSet<Job>()
    private val swept: Job = scope.launch(io) { sweep() }
    private val _encoding = MutableStateFlow(false)

    /**
     * Feed cuts (by cache name) that couldn't be made in this process (T51): a re-share goes straight to the video
     * instead of failing the same encode again. Cleared by [cancelAndClear], and with the process.
     */
    private val failedFeeds = HashSet<String>()

    /** Some encode (a share or a progress share) is running: the music pauses for the export (T42). */
    val encoding: StateFlow<Boolean> = _encoding.asStateFlow()

    fun state(ref: CanvasRef): StateFlow<EncodeState> = flow(ref).asStateFlow()

    /** An encode of [ref] is running or still unwinding from a Cancel. */
    fun isRunning(ref: CanvasRef): Boolean = lock.locked { jobs[ref]?.isCompleted == false }

    /** Share tap. Does nothing while this canvas is already encoding (single-flight). */
    fun share(request: R) {
        val ref = request.ref
        lock.locked {
            val previous = jobs[ref]
            if (previous?.isActive == true) return@locked
            val job = scope.launch(io, start = CoroutineStart.LAZY) {
                // A cancelled encode may still be deleting its partial file.
                previous?.join()
                run(request)
            }
            jobs[ref] = job
            _encoding.value = true
            job.invokeOnCompletion {
                lock.locked {
                    if (jobs[ref] === job) jobs.remove(ref)
                    expired.remove(job)
                    _encoding.value = jobs.isNotEmpty()
                }
            }
            job.start()
        }
    }

    /** The sheet's Cancel: stops the encode, which deletes its partial file. Back to completion, no message. */
    fun cancel(ref: CanvasRef) {
        lock.locked {
            jobs[ref]?.cancel()
            flow(ref).value = EncodeState.Idle
        }
    }

    /**
     * The system stopped [ref]'s encode while the app was in the background (iOS: the background time ran out, or the
     * GPU was taken away; eng D4, D22, OV-1a). Like a Cancel it stops at a frame boundary and deletes the partial
     * file, but a finished share's pending marker stays, so [takeKilledNotice] tells the completion screen once. A
     * progress share's marker goes: its sheet closes with no message (design D4).
     */
    fun expire(ref: CanvasRef) {
        lock.locked {
            val job = jobs[ref]?.takeIf { it.isActive } ?: return@locked
            expired += job
            job.cancel()
            flow(ref).value = EncodeState.Idle
        }
    }

    /**
     * A gem was placed on [ref] (eng E4d, #36): a progress encode running for it is out of date, so it stops like a
     * Cancel. A finished result waiting for the share sheet stays.
     */
    override fun onPlaced(ref: CanvasRef) {
        if (isRunning(ref)) cancel(ref)
    }

    /** The result was shown or handed to the share sheet. */
    fun acknowledge(ref: CanvasRef) {
        lock.locked {
            val f = flow(ref)
            if (f.value !is EncodeState.Running) f.value = EncodeState.Idle
        }
    }

    /**
     * Start over, Play again, Delete and Delete all (eng E4d, R-X1): stops the encode and waits for it, then deletes
     * the canvas's cached MP4s and PNGs, partial files and pending marker, so a replay gets a fresh video.
     */
    override suspend fun cancelAndClear(ref: CanvasRef) {
        val job = lock.locked { jobs.remove(ref).also { _encoding.value = jobs.isNotEmpty() } }
        job?.cancelAndJoin()
        lock.locked { failedFeeds.removeAll { it.startsWith("${ref.id}.") } }
        withContext(io) {
            filesOf(ref).forEach(files::delete)
            files.delete(markerOf(ref))
            files.delete(progressMarkerOf(ref))
        }
        lock.locked { flow(ref).value = EncodeState.Idle }
    }

    /**
     * True once, on the completion screen, when the last encode of [ref] was killed with the process or stopped by
     * [expire]: its pending marker is there, no encode is running and no finished MP4 exists. The marker is deleted
     * either way. An expired encode still unwinding is waited for.
     */
    suspend fun takeKilledNotice(ref: CanvasRef): Boolean {
        swept.join()
        lock.locked { jobs[ref]?.takeUnless { it.isActive } }?.join()
        if (isRunning(ref)) return false
        return withContext(io) {
            val marker = markerOf(ref)
            if (!files.isFile(marker)) return@withContext false
            files.delete(marker)
            filesOf(ref).none { it.endsWith(".mp4") && !isProgress(it) }
        }
    }

    private suspend fun run(request: R) {
        swept.join()
        val ref = request.ref
        val context = currentCoroutineContext()
        val job = context[Job]!!
        val name = "${request.key}.${language()}"
        val video = "$dir/$name.mp4"
        val feedName = request.takeIf { feedCuts && it.feedCut }?.feed()?.let { "${it.key}.${language()}" }
        val feed = feedName?.takeUnless { n -> lock.locked { n in failedFeeds } }?.let { request.feed() }
        val feedVideo = feed?.let { "$dir/$feedName.mp4" }
        if (files.isFile(video) && (feedVideo == null || files.isFile(feedVideo))) {
            post(ref, job, EncodeState.Video(video, feedVideo))
            return
        }
        val feedFrames = if (feed != null) FeedFramePlan.FRAMES else 0
        val videoFrames = if (files.isFile(video)) 0 else FramePlan(request.log.size, photoIntro = false, endCard = request.endCard).frameCount
        post(ref, job, EncodeState.Running(0, videoFrames + feedFrames))
        val marker = if (request.inProgress) progressMarkerOf(ref) else markerOf(ref)
        val started = nowNanos()
        try {
            files.mkdirs(dir)
            files.createNew(marker)
            var outcome: ChainOutcome? = null
            val result = if (files.isFile(video)) {
                EncodeState.Video(video)
            } else {
                val chain = FallbackChain(
                    backend = backend(request) { target -> partialOf(ref, target) },
                    report = { reporter.report(TimelapseAttemptException(ref, it)) },
                )
                val made = chain.run(onProgress = progress(ref, job, before = 0, after = feedFrames), checkCancelled = { context.ensureActive() })
                outcome = made
                when (made) {
                    is ChainOutcome.Video -> publish(ref, partialOf(ref, made.target), video)?.let { EncodeState.Video(it) }
                    ChainOutcome.Picture -> publish(ref, partialOf(ref, null), "$dir/$name.png")?.let { EncodeState.Picture(it) }
                    ChainOutcome.Failed -> EncodeState.Failed
                    ChainOutcome.DiskFull -> EncodeState.DiskFull
                }
            }
            if (outcome != null) {
                val wallMs = (nowNanos() - started) / 1_000_000
                log("time-lapse ${ref.id}: $outcome in $wallMs ms")
                // Eng finding 16: how long encodes really take: the video's own, before any feed cut (T51). Analytics
                // measures it across phones (consented players); the Crashlytics keys only ride along with later reports.
                analytics.log(AnalyticsEvent.timelapseMade(ref, request.pattern.width, request.pattern.height, outcomeName(outcome), wallMs))
                reporter.setKey(KEY_WALL_MS, wallMs.toString())
                reporter.setKey(KEY_OUTCOME, outcomeName(outcome))
            }
            val shared = if (result is EncodeState.Video && feed != null && feedVideo != null) {
                val feedStarted = nowNanos()
                val cut = feedCut(feed, feedVideo, keep = result.path, job, before = videoFrames, context)
                // A full disk can be freed, so that one is tried again on the next share.
                if (cut == FeedCut.FAILED && canvasExists(ref)) lock.locked { failedFeeds += feedName }
                log("time-lapse ${ref.id}: feed cut ${cut.name.lowercase()} in ${(nowNanos() - feedStarted) / 1_000_000} ms")
                EncodeState.Video(result.path, feedVideo.takeIf { cut == FeedCut.MADE })
            } else {
                result
            }
            files.delete(marker)
            // Null: the canvas was deleted meanwhile, so there's nothing to show.
            post(ref, job, shared ?: EncodeState.Idle)
        } catch (e: CancellationException) {
            // An expired finished share keeps its marker for the notice (design D4); a Cancel or a progress share doesn't.
            val keep = !request.inProgress && lock.locked { job in expired }
            if (keep) partialsOf(ref).forEach(files::delete) else files.delete(marker)
            throw e
        } catch (e: Exception) {
            reporter.report(TimelapseException(ref, e))
            partialsOf(ref).forEach(files::delete)
            files.delete(marker)
            post(ref, job, EncodeState.Failed)
        }
    }

    /** How a feed cut (T51) ended. */
    private enum class FeedCut { MADE, FAILED, DISK_FULL, GONE }

    /**
     * The feed cut (T51) into [target], after the video [keep]: the 1080 and 720 targets, no picture. Each failed
     * attempt is a non-fatal; [FeedCut.GONE]: the canvas was deleted meanwhile.
     */
    private fun feedCut(request: R, target: String, keep: String, job: Job, before: Int, context: CoroutineContext): FeedCut {
        val ref = request.ref
        if (files.isFile(target)) return FeedCut.MADE
        return try {
            val chain = FallbackChain(
                backend = backend(request) { t -> feedPartialOf(ref, t) },
                report = { reporter.report(TimelapseAttemptException(ref, it)) },
                picture = false,
            )
            when (val made = chain.run(onProgress = progress(ref, job, before, after = 0), checkCancelled = { context.ensureActive() })) {
                is ChainOutcome.Video -> if (publish(ref, feedPartialOf(ref, made.target), target, keep) != null) FeedCut.MADE else FeedCut.GONE
                ChainOutcome.DiskFull -> FeedCut.DISK_FULL
                ChainOutcome.Failed, ChainOutcome.Picture -> FeedCut.FAILED
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            reporter.report(TimelapseException(ref, e))
            partialsOf(ref).forEach(files::delete)
            FeedCut.FAILED
        }
    }

    /**
     * One attempt's progress as the share's: [before] frames already done, [after] still to come. Only upward
     * whole-percent steps: the sheet has nothing new to draw in between, and a fallback attempt restarting from 0
     * holds the bar where it was until it passes it (the drop is silent).
     */
    private fun progress(ref: CanvasRef, job: Job, before: Int, after: Int): (Int, Int) -> Unit = { done, total ->
        val current = lock.locked { flow(ref).value } as? EncodeState.Running
        val next = EncodeState.Running(before + done, before + total + after)
        if (current == null || next.percent > current.percent) post(ref, job, next)
    }

    /** Only the canvas's current, uncancelled encode may move its state, so a late frame can't undo a Cancel. */
    private fun post(ref: CanvasRef, job: Job, state: EncodeState) {
        lock.locked { if (jobs[ref] === job && job.isActive) flow(ref).value = state }
    }

    /**
     * Renames the partial into the cache if the canvas still exists (eng E4d); older results of it are dropped, except
     * [keep] (the video a feed cut is made beside, T51).
     */
    private fun publish(ref: CanvasRef, partial: String, target: String, keep: String? = null): String? {
        if (!canvasExists(ref)) {
            files.delete(partial)
            return null
        }
        filesOf(ref).filter { it != partial && it != target && it != keep && !it.endsWith(PARTIAL) }.forEach(files::delete)
        files.mkdirs(target.substringBeforeLast('/'))
        if (!files.rename(partial, target)) {
            files.delete(partial)
            return null
        }
        return target
    }

    /**
     * App start: partial files are from encodes that died with the process. Markers stay for [takeKilledNotice],
     * except a progress share's, which nothing reads.
     */
    private fun sweep() {
        files.names(dir).filter { it.endsWith(PARTIAL) }.forEach { files.delete("$dir/$it") }
        files.names(files.root).filter { it.endsWith(PROGRESS_MARKER) }.forEach { files.delete("${files.root}/$it") }
    }

    private fun flow(ref: CanvasRef) = lock.locked { states.getOrPut(ref) { MutableStateFlow(EncodeState.Idle) } }

    /** The paths of [ref]'s files in [dir]. */
    private fun filesOf(ref: CanvasRef): List<String> =
        files.names(dir).filter { it.startsWith("${ref.id}.") }.map { "$dir/$it" }

    private fun partialsOf(ref: CanvasRef): List<String> = filesOf(ref).filter { it.endsWith(PARTIAL) }

    fun partialOf(ref: CanvasRef, target: EncodeTarget?): String =
        "$dir/" + if (target == null) "${ref.id}.png$PARTIAL" else "${ref.id}.${target.width}x${target.height}.mp4$PARTIAL"

    fun feedPartialOf(ref: CanvasRef, target: EncodeTarget?): String =
        "$dir/${ref.id}.${EncodeJob.FEED}.${target?.let { "${it.width}x${it.height}" } ?: "none"}.mp4$PARTIAL"

    fun markerOf(ref: CanvasRef): String = "${files.root}/encode-${ref.id}.pending"

    fun progressMarkerOf(ref: CanvasRef): String = "${files.root}/encode-${ref.id}$PROGRESS_MARKER"

    private fun isProgress(path: String) = ".${EncodeJob.PROGRESS}." in path.substringAfterLast('/')

    companion object {
        const val DIR = "timelapse"

        /** Crashlytics custom keys: the last encode's wall time in ms and how it ended. */
        const val KEY_WALL_MS = "encode_wall_ms"
        const val KEY_OUTCOME = "encode_outcome"

        fun outcomeName(outcome: ChainOutcome): String = when (outcome) {
            is ChainOutcome.Video -> "video_${outcome.target.height}"
            ChainOutcome.Picture -> "picture"
            ChainOutcome.Failed -> "failed"
            ChainOutcome.DiskFull -> "disk_full"
        }
        private const val PARTIAL = ".partial"
        private const val PROGRESS_MARKER = ".${EncodeJob.PROGRESS}.pending"
    }
}
