package com.brewingbytes.gemmory.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.dataWithContentsOfFile
import platform.posix.EDQUOT
import platform.posix.EINTR
import platform.posix.ENOSPC
import platform.posix.F_FULLFSYNC
import platform.posix.O_CREAT
import platform.posix.O_RDONLY
import platform.posix.O_TRUNC
import platform.posix.O_WRONLY
import platform.posix.close
import platform.posix.errno
import platform.posix.fcntl
import platform.posix.fsync
import platform.posix.memcpy
import platform.posix.open
import platform.posix.rename
import platform.posix.unlink
import platform.posix.write

/**
 * [FileStore] over the folder [root] (iOS Stage 2, eng D8): POSIX writes made durable with `F_FULLFSYNC`, which
 * reaches the flash where a plain `fsync` on Apple's platforms only reaches the drive's cache. The same paths and steps
 * as Android's `AtomicFiles` (temp file + [FileStore.TEMP_SUFFIX], sync, rename, folder sync), so `CanvasRepository`
 * runs unchanged.
 *
 * [neverBackedUp] are folders under [root] that iCloud and Finder backups skip ([StorageLayout.neverBackedUp], OV-9):
 * each is created and marked at once, and marked again whenever a folder in it is made, so deleting and recreating it
 * can't leave it backed up.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosFileStore(private val root: String, private val neverBackedUp: List<String> = emptyList()) : FileStore {
    private val manager get() = NSFileManager.defaultManager

    init {
        manager.createDirectoryAtPath(root, withIntermediateDirectories = true, attributes = null, error = null)
        for (folder in neverBackedUp) mkdirs(folder)
    }

    private fun full(path: String): String {
        require(path.isNotEmpty() && !path.startsWith("/") && path.split('/').none { it == ".." }) { "not a store path: $path" }
        return "$root/$path"
    }

    private fun isFile(full: String): Boolean = memScoped {
        val dir = alloc<kotlinx.cinterop.BooleanVar>()
        manager.fileExistsAtPath(full, isDirectory = dir.ptr) && !dir.value
    }

    private fun isDir(full: String): Boolean = memScoped {
        val dir = alloc<kotlinx.cinterop.BooleanVar>()
        manager.fileExistsAtPath(full, isDirectory = dir.ptr) && dir.value
    }

    override fun read(path: String): ByteArray? {
        val f = full(path)
        if (!isFile(f)) return null
        val data = NSData.dataWithContentsOfFile(f) ?: throw FileStoreException("read $path failed", diskFull = false)
        return data.toByteArray()
    }

    override fun writeAtomic(path: String, bytes: ByteArray) {
        val target = full(path)
        val tmp = target + FileStore.TEMP_SUFFIX
        try {
            writeSynced(tmp, bytes)
            if (rename(tmp, target) != 0) fail("rename $path")
        } catch (e: FileStoreException) {
            unlink(tmp)
            throw e
        }
        syncFolder(target.substringBeforeLast('/'))
    }

    private fun writeSynced(file: String, bytes: ByteArray) {
        val fd = open(file, O_WRONLY or O_CREAT or O_TRUNC, FILE_MODE)
        if (fd < 0) fail("open ${file.substringAfterLast('/')}")
        try {
            if (bytes.isNotEmpty()) {
                bytes.usePinned { pinned ->
                    var done = 0
                    while (done < bytes.size) {
                        val n = write(fd, pinned.addressOf(done), (bytes.size - done).convert()).toInt()
                        if (n < 0) {
                            if (errno == EINTR) continue
                            fail("write ${file.substringAfterLast('/')}")
                        }
                        done += n
                    }
                }
            }
            // F_FULLFSYNC isn't supported on every file system; fsync is the fallback (sqlite does the same).
            if (fcntl(fd, F_FULLFSYNC) == -1 && fsync(fd) != 0) fail("sync ${file.substringAfterLast('/')}")
        } finally {
            close(fd)
        }
    }

    override fun exists(path: String): Boolean = manager.fileExistsAtPath(full(path))

    override fun isDirectory(path: String): Boolean = isDir(full(path))

    override fun list(path: String): List<String> {
        val f = full(path)
        if (!isDir(f)) return emptyList()
        return manager.contentsOfDirectoryAtPath(f, error = null).orEmpty().map { it as String }.sorted()
    }

    override fun delete(path: String): Boolean {
        val f = full(path)
        return isFile(f) && unlink(f) == 0
    }

    override fun mkdirs(path: String): Boolean {
        val f = full(path)
        if (!isDir(f)) manager.createDirectoryAtPath(f, withIntermediateDirectories = true, attributes = null, error = null)
        neverBackedUp.filter { path == it || path.startsWith("$it/") }.forEach { excludeFromBackup(full(it)) }
        return isDir(f)
    }

    override fun moveDir(from: String, to: String) {
        val target = full(to)
        if (manager.fileExistsAtPath(target)) throw FileStoreException("move $from failed: exists", diskFull = false)
        if (rename(full(from), target) != 0) fail("move $from")
        syncFolder(target.substringBeforeLast('/'))
    }

    override fun copy(from: String, to: String) {
        val bytes = read(from) ?: throw FileStoreException("copy $from failed: no file", diskFull = false)
        writeAtomic(to, bytes)
    }

    override fun deleteRecursive(path: String): Boolean {
        val f = full(path)
        if (manager.fileExistsAtPath(f)) manager.removeItemAtPath(f, error = null)
        return !manager.fileExistsAtPath(f)
    }

    override fun syncDir(path: String) = syncFolder(full(path))

    private fun syncFolder(dir: String) {
        val fd = open(dir, O_RDONLY)
        if (fd < 0) return
        if (fcntl(fd, F_FULLFSYNC) == -1) fsync(fd)
        close(fd)
    }

    private fun excludeFromBackup(dir: String) {
        NSURL.fileURLWithPath(dir, isDirectory = true).setResourceValue(true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    }

    /** Whether iOS backups skip the folder [path] (for tests). */
    fun isExcludedFromBackup(path: String): Boolean {
        val values = NSURL.fileURLWithPath(full(path), isDirectory = true)
            .resourceValuesForKeys(listOf(NSURLIsExcludedFromBackupKey), error = null)
        return values?.get(NSURLIsExcludedFromBackupKey) == true
    }

    private fun fail(what: String): Nothing {
        val code = errno
        throw FileStoreException("$what failed: errno $code", diskFull = code == ENOSPC || code == EDQUOT)
    }

    private companion object {
        /** rw------- : the app's files are its own. */
        const val FILE_MODE = 0x180
    }
}

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val bytes = ByteArray(size)
    if (size > 0) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
