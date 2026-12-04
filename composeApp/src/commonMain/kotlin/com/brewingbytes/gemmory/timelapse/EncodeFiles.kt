package com.brewingbytes.gemmory.timelapse

/**
 * The cache folder [EncodeManager] keeps its videos, partial files and pending markers in, by path (iOS Stage 2,
 * T65): Android's `cacheDir` through `java.io.File`, iOS's `Caches` through `NSFileManager`. The files hold rendered
 * video only, never the photo, and are never backed up on either platform.
 */
interface EncodeFiles {
    /** The cache folder: the pending markers sit in it, the videos in its [EncodeManager.DIR] folder. */
    val root: String

    /** The names of the files in [dir]; empty when it doesn't exist. */
    fun names(dir: String): List<String>

    fun isFile(path: String): Boolean

    /** Deletes [path] if it's there. Never throws. */
    fun delete(path: String)

    /** Moves [from] onto [to], replacing it: false when that failed (the partial is then left for the caller). */
    fun rename(from: String, to: String): Boolean

    fun mkdirs(dir: String)

    /** Creates an empty [path] unless it exists. */
    fun createNew(path: String)
}
