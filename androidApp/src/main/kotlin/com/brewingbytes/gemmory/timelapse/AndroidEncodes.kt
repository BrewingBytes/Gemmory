package com.brewingbytes.gemmory.timelapse

import android.util.Log
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import java.io.File

/** Android's encodes: the shared [EncodeManager] over [EncodeRequest]s with their source photo as a file. */
typealias AndroidEncodes = EncodeManager<EncodeRequest>

/** A finished video as a file (the shared [EncodeState] names it by path). */
val EncodeState.Video.file: File get() = File(path)

/** The feed cut beside a finished video as a file (T51); null when there isn't one. */
val EncodeState.Video.feed: File? get() = feedPath?.let(::File)

/** The before/after PNG as a file. */
val EncodeState.Picture.file: File get() = File(path)

/** [EncodeFiles] in [cacheDir] through `java.io.File` (iOS Stage 2 moved the manager to common code, T65). */
class JavaEncodeFiles(private val cacheDir: File) : EncodeFiles {
    override val root: String get() = cacheDir.path

    override fun names(dir: String): List<String> = File(dir).list()?.toList().orEmpty()

    override fun isFile(path: String): Boolean = File(path).isFile

    override fun delete(path: String) {
        File(path).delete()
    }

    override fun rename(from: String, to: String): Boolean = File(from).renameTo(File(to))

    override fun mkdirs(dir: String) {
        File(dir).mkdirs()
    }

    override fun createNew(path: String) {
        File(path).createNewFile()
    }
}

/**
 * The app's [EncodeManager] in [cacheDir]: the same arguments as before the move, with the backend's partial file as a
 * [File] and the log in Logcat.
 */
fun EncodeManager(
    cacheDir: File,
    scope: CoroutineScope,
    backend: (EncodeRequest, (EncodeTarget?) -> File) -> EncodeBackend,
    canvasExists: (CanvasRef) -> Boolean,
    reporter: NonFatalReporter = NonFatalReporter.Logcat,
    analytics: Analytics = Analytics.None,
    io: CoroutineDispatcher = Dispatchers.IO,
    log: (String) -> Unit = { Log.i("Gemmory", it) },
    nowNanos: () -> Long = System::nanoTime,
    language: () -> String = { "en" },
    feedCuts: Boolean = true,
): AndroidEncodes = EncodeManager(
    files = JavaEncodeFiles(cacheDir),
    scope = scope,
    backend = { request, partialOf -> backend(request) { target -> File(partialOf(target)) } },
    canvasExists = canvasExists,
    reporter = reporter,
    analytics = analytics,
    io = io,
    log = log,
    nowNanos = nowNanos,
    language = language,
    feedCuts = feedCuts,
)

/** The finished share's pending marker of [ref] as a file. */
fun AndroidEncodes.markerFile(ref: CanvasRef): File = File(markerOf(ref))

/** The progress share's pending marker of [ref] as a file. */
fun AndroidEncodes.progressMarkerFile(ref: CanvasRef): File = File(progressMarkerOf(ref))
