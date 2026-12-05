package com.brewingbytes.gemmory.timelapse

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager

/**
 * [EncodeFiles] in [root] (the app's Caches folder) through `NSFileManager` (iOS Stage 2, T65). Caches is never backed
 * up, and the launch sweep deletes `Caches/timelapse` (gemmory-ios.md, the iOS photo-derived locations).
 */
@OptIn(ExperimentalForeignApi::class)
class NsEncodeFiles(override val root: String) : EncodeFiles {
    private val fm get() = NSFileManager.defaultManager

    override fun names(dir: String): List<String> =
        fm.contentsOfDirectoryAtPath(dir, error = null).orEmpty().map { it as String }

    override fun isFile(path: String): Boolean = fm.fileExistsAtPath(path)

    override fun delete(path: String) {
        fm.removeItemAtPath(path, error = null)
    }

    override fun rename(from: String, to: String): Boolean {
        // moveItem refuses to replace, unlike POSIX rename: drop the old one first (a re-share made it again).
        if (fm.fileExistsAtPath(to)) fm.removeItemAtPath(to, error = null)
        return fm.moveItemAtPath(from, toPath = to, error = null)
    }

    override fun mkdirs(dir: String) {
        fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
    }

    override fun createNew(path: String) {
        if (!fm.fileExistsAtPath(path)) fm.createFileAtPath(path, contents = null, attributes = null)
    }
}
