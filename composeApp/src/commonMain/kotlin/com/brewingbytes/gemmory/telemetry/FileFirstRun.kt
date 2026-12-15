package com.brewingbytes.gemmory.telemetry

import com.brewingbytes.gemmory.policy.CheckedStateStore
import com.brewingbytes.gemmory.policy.FirstRunAsk
import com.brewingbytes.gemmory.policy.FirstRunCodec
import com.brewingbytes.gemmory.policy.FirstRunFunnel
import com.brewingbytes.gemmory.policy.FirstRunState
import com.brewingbytes.gemmory.policy.NewPlayer
import com.brewingbytes.gemmory.policy.WhereFoundAnswer
import com.brewingbytes.gemmory.save.Decoded
import com.brewingbytes.gemmory.storage.FileStore
import com.brewingbytes.gemmory.storage.FileStoreException
import com.brewingbytes.gemmory.storage.KeyValueStore
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.sync.SyncLock

/**
 * The launch funnel (T46) and T56's question on iOS (Stage 2, T65): Android's `FirstRun` over the common stores. Whether
 * this install is fresh ([NewPlayer]) is read from the disk when this is made, before anything of the launch writes:
 * a canvas folder, the achievements file, the streak's key-value file, or the backed-up [marker] ("new_player",
 * written at the first foreground, so a process iOS starts in the background doesn't use up "fresh"). The funnel
 * itself is [StorageLayout.FIRST_RUN_FILE] in [files], a folder kept out of backup: a restored phone never inherits a
 * pending `first_gem` or a T56 decision. iOS has no install referrer, so nothing here reads one (CEO D7: no share
 * landing). Safe from any thread.
 */
class FileFirstRun(
    private val files: FileStore,
    private val marker: KeyValueStore,
    streak: KeyValueStore,
    /** UI tests only (`-first-run`): a launch counted as fresh whatever is on the disk, as Android's connected tests do. */
    forceFresh: Boolean = false,
    private val reporter: NonFatalReporter? = null,
) {
    private val lock = SyncLock()

    /** Nothing of a played install was on the disk when this launch started. */
    val freshDisk: Boolean = forceFresh || NewPlayer.isFresh(
        NewPlayer.Disk(
            canvas = hasCanvas(files),
            achievements = files.exists(StorageLayout.ACHIEVEMENTS),
            streak = streak.keys.isNotEmpty(),
            marker = marker.getBoolean(LAUNCHED, false),
        ),
    )

    private val funnel = FirstRunFunnel(Funnel(files, reporter))

    /** The app came to the screen for the first time in this process: a fresh install's clock starts, the marker is written. */
    fun onFirstForeground(nowMillis: Long) = lock.locked {
        if (freshDisk) funnel.begin(nowMillis)
        if (!marker.getBoolean(LAUNCHED, false)) marker.edit(commit = true) { putBoolean(LAUNCHED, true) }
    }

    /** Consent has settled: whether to log `first_launch` (once, a fresh install only). */
    fun launchDue(): Boolean = lock.locked { funnel.launchDue() }

    /** A gem was placed: `first_gem`'s milliseconds since the first launch, once for a fresh install; else null. */
    fun gemPlaced(nowMillis: Long): Long? = lock.locked { funnel.gemPlaced(nowMillis) }

    /**
     * A fresh finish (T56): whether to show "Where did you find Gemmory?", decided and saved once, at a first-run
     * install's first fresh finish. A decision that didn't reach the disk shows nothing and is reported.
     */
    fun firstRunAsk(analyticsGranted: Boolean, seed: Long, firstFinish: Boolean): FirstRunAsk = lock.locked {
        funnel.firstRunAsk(analyticsGranted, seed, firstFinish).also {
            if (it == FirstRunAsk.SaveFailed) reporter?.report(IllegalStateException("T56 decision not saved"))
        }
    }

    fun whereFoundDue(): Boolean = lock.locked { funnel.whereFoundDue() }

    fun whereFoundOpen(): Boolean = lock.locked { funnel.whereFoundOpen() }

    fun whereFoundShown() = lock.locked { funnel.whereFoundShown() }

    fun whereFoundAnswered(answer: WhereFoundAnswer): Boolean = lock.locked { funnel.whereFoundAnswered(answer) }

    /** The funnel's file: a write that failed is reported, and [trySave] says so (eng R1). */
    private class Funnel(private val files: FileStore, private val reporter: NonFatalReporter?) : CheckedStateStore<FirstRunState> {
        override fun load(): FirstRunState? {
            val bytes = try {
                files.read(StorageLayout.FIRST_RUN_FILE)
            } catch (e: FileStoreException) {
                reporter?.report(e)
                null
            } ?: return null
            return when (val d = FirstRunCodec.decode(bytes)) {
                is Decoded.Ok -> d.value
                is Decoded.Refused -> {
                    reporter?.report(FileStoreException("first_run: ${d.reason}", diskFull = false))
                    null
                }
            }
        }

        override fun trySave(value: FirstRunState): Boolean = try {
            files.mkdirs(StorageLayout.TELEMETRY)
            files.writeAtomic(StorageLayout.FIRST_RUN_FILE, FirstRunCodec.encode(value))
            true
        } catch (e: FileStoreException) {
            reporter?.report(e)
            false
        }
    }

    private companion object {
        /** The marker's key, as Android's. */
        const val LAUNCHED = "launched"

        /** A canvas directory, `canvases/<kind>/<id>/`: an empty `canvases/<kind>/` isn't a canvas. */
        fun hasCanvas(files: FileStore): Boolean =
            files.list(StorageLayout.CANVASES).any { kind ->
                val dir = "${StorageLayout.CANVASES}/$kind"
                files.isDirectory(dir) && files.list(dir).any { files.isDirectory("$dir/$it") }
            }
    }
}
