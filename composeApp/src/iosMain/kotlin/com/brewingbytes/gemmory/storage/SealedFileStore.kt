package com.brewingbytes.gemmory.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create

/**
 * The photo canvases' key (iOS eng D11): AES-GCM under a 256-bit key that lives in this phone's Keychain only
 * (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`, never synced), so a canvas copied to another phone, by a backup
 * or by Quick Start, can't be read there. Implemented in Swift with CryptoKit (`KeychainPhotoCipher`).
 */
interface PhotoCipher {
    /** Whether the key can be read now: false only before the phone's first unlock since it started. */
    fun keyReady(): Boolean

    /** [plain] sealed under the key (nonce, ciphertext and tag together), or null when the key can't be read now. */
    fun seal(plain: NSData): NSData?

    /** The plain bytes of [sealed], or null when it doesn't open: another key, damage, or the key not readable now. */
    fun open(sealed: NSData): NSData?
}

/**
 * [inner] with every file under [StorageLayout.PHOTO_CANVASES] sealed by [cipher] (iOS eng D11): a photo canvas is
 * written encrypted and read back plain, so `CanvasRepository` never sees the difference. Other paths pass through.
 *
 * A photo file that doesn't open while the key is readable belongs to another phone (or is damaged): it is deleted and
 * reads as missing, so the canvas shows as damaged and can be deleted, never as someone else's photo. While the key
 * can't be read (before the first unlock) nothing is deleted; the read fails and is tried again later.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class SealedFileStore(private val inner: FileStore, private val cipher: PhotoCipher) : FileStore by inner {
    private fun sealed(path: String) = path.startsWith(StorageLayout.PHOTO_CANVASES + "/")

    override fun read(path: String): ByteArray? {
        val raw = inner.read(path) ?: return null
        if (!sealed(path)) return raw
        return open(path, raw)
    }

    private fun open(path: String, raw: ByteArray): ByteArray? {
        val plain = if (raw.size > MAGIC.size && raw.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            cipher.open(raw.copyOfRange(MAGIC.size, raw.size).toNSData())
        } else {
            null
        }
        if (plain != null) return plain.toByteArray()
        if (!cipher.keyReady()) throw FileStoreException("read $path: the key can't be read before the first unlock", diskFull = false)
        inner.delete(path)
        return null
    }

    override fun writeAtomic(path: String, bytes: ByteArray) {
        if (!sealed(path)) return inner.writeAtomic(path, bytes)
        val box = cipher.seal(bytes.toNSData())
            ?: throw FileStoreException("write $path: the key can't be read before the first unlock", diskFull = false)
        inner.writeAtomic(path, MAGIC + box.toByteArray())
    }

    override fun copy(from: String, to: String) {
        val bytes = read(from) ?: throw FileStoreException("copy $from failed: no file", diskFull = false)
        writeAtomic(to, bytes)
    }

    /**
     * Deletes every photo canvas this phone can't open, before anything lists them (iOS eng D11): each canvas's grid is
     * tried, and one that doesn't open with the key readable goes whole. Nothing goes while the key can't be read.
     * Staging folders (`.<id>.new`) are the repository's own sweep. Returns the ids deleted.
     */
    fun deleteUnreadablePhotoCanvases(): List<String> {
        if (!cipher.keyReady()) return emptyList()
        val deleted = mutableListOf<String>()
        for (id in inner.list(StorageLayout.PHOTO_CANVASES)) {
            if (id.startsWith(".")) continue
            val dir = "${StorageLayout.PHOTO_CANVASES}/$id"
            if (!inner.isDirectory(dir)) continue
            val grid = "$dir/${CanvasRepository.GRID}"
            val raw = inner.read(grid) ?: continue
            if (open(grid, raw) == null) {
                inner.deleteRecursive(dir)
                deleted += id
            }
        }
        return deleted
    }

    companion object {
        /** Marks a sealed file, version 1: "GMC1", then CryptoKit's combined box. */
        val MAGIC = "GMC1".encodeToByteArray()
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
