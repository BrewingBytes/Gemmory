package com.brewingbytes.gemmory.storage

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Photo canvases sealed to this phone (iOS eng D11): another phone's file is deleted, a locked phone deletes nothing,
 * and every photo-derived path is out of backups and sealed (the iOS BackupRules mirror). The cipher here stands in
 * for the Swift `KeychainPhotoCipher`, whose own check is `PhotoCipherTests` (the UI test of `-cipher-check`).
 */
@OptIn(ExperimentalForeignApi::class)
class SealedFileStoreTest {
    private val root = NSTemporaryDirectory() + "sealed-" + NSUUID().UUIDString
    private val folders = StorageLayout.neverBackedUp.filterIsInstance<StorageLayout.Kept.Folder>().map { it.path }
    private val disk = IosFileStore(root, folders)

    @AfterTest
    fun cleanUp() {
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
    }

    /**
     * "Seals" by prefixing its key byte and XOR-ing the rest with it: another key's file doesn't open. [ready] false is
     * a phone not unlocked yet.
     */
    private class KeyCipher(var key: Byte, var ready: Boolean = true) : PhotoCipher {
        override fun keyReady() = ready

        override fun seal(plain: NSData): NSData? =
            if (ready) (byteArrayOf(key) + plain.toByteArray().map { (it.toInt() xor key.toInt()).toByte() }).toNSData() else null

        override fun open(sealed: NSData): NSData? {
            val bytes = sealed.toByteArray()
            if (!ready || bytes.isEmpty() || bytes[0] != key) return null
            return bytes.copyOfRange(1, bytes.size).map { (it.toInt() xor key.toInt()).toByte() }.toByteArray().toNSData()
        }
    }

    private val photo = "${StorageLayout.PHOTO_CANVASES}/p1/${CanvasRepository.GRID}"
    private val secret = "a photo's grid".encodeToByteArray()

    @Test
    fun photoFilesAreSealedOnDiskAndReadBackPlain() {
        val store = SealedFileStore(disk, KeyCipher(7))
        store.mkdirs("${StorageLayout.PHOTO_CANVASES}/p1")
        store.writeAtomic(photo, secret)
        val raw = assertNotNull(disk.read(photo))
        assertContentEquals(SealedFileStore.MAGIC, raw.copyOfRange(0, 4))
        assertFalse(raw.decodeToString().contains("a photo's grid"), "the plain bytes are on disk")
        assertContentEquals(secret, store.read(photo))

        store.copy(photo, "${StorageLayout.PHOTO_CANVASES}/p1/copy")
        assertContentEquals(SealedFileStore.MAGIC, disk.read("${StorageLayout.PHOTO_CANVASES}/p1/copy")!!.copyOfRange(0, 4))

        store.mkdirs(StorageLayout.BUNDLED_CANVASES)
        store.writeAtomic("${StorageLayout.BUNDLED_CANVASES}/save", secret)
        assertContentEquals(secret, disk.read("${StorageLayout.BUNDLED_CANVASES}/save"), "a bundled save isn't sealed")
    }

    @Test
    fun anotherPhonesFileIsDeletedAndReadsAsMissing() {
        val mine = KeyCipher(7)
        SealedFileStore(disk, KeyCipher(1)).apply {
            mkdirs("${StorageLayout.PHOTO_CANVASES}/p1")
            writeAtomic(photo, secret)
        }
        val store = SealedFileStore(disk, mine)
        assertNull(store.read(photo))
        assertFalse(disk.exists(photo), "the file stayed")
    }

    @Test
    fun aPlainOrDamagedPhotoFileIsDeletedToo() {
        disk.mkdirs("${StorageLayout.PHOTO_CANVASES}/p1")
        disk.writeAtomic(photo, secret)
        assertNull(SealedFileStore(disk, KeyCipher(7)).read(photo))
        assertFalse(disk.exists(photo))
    }

    @Test
    fun aLockedPhoneDeletesNothing() {
        val cipher = KeyCipher(7)
        val store = SealedFileStore(disk, cipher)
        store.mkdirs("${StorageLayout.PHOTO_CANVASES}/p1")
        store.writeAtomic(photo, secret)

        cipher.ready = false
        assertFailsWith<FileStoreException> { store.read(photo) }
        assertFailsWith<FileStoreException> { store.writeAtomic(photo, secret) }
        assertTrue(store.deleteUnreadablePhotoCanvases().isEmpty())
        assertTrue(disk.exists(photo))

        cipher.ready = true
        assertContentEquals(secret, store.read(photo), "readable again after the unlock")
    }

    @Test
    fun theLaunchSweepDeletesOnlyCanvasesSealedElsewhere() {
        SealedFileStore(disk, KeyCipher(1)).apply {
            mkdirs("${StorageLayout.PHOTO_CANVASES}/theirs")
            writeAtomic("${StorageLayout.PHOTO_CANVASES}/theirs/${CanvasRepository.GRID}", secret)
            writeAtomic("${StorageLayout.PHOTO_CANVASES}/theirs/${CanvasRepository.SOURCE}", secret)
        }
        val store = SealedFileStore(disk, KeyCipher(7))
        store.mkdirs("${StorageLayout.PHOTO_CANVASES}/mine")
        store.writeAtomic("${StorageLayout.PHOTO_CANVASES}/mine/${CanvasRepository.GRID}", secret)
        store.mkdirs("${StorageLayout.PHOTO_CANVASES}/.staged.new")

        assertEquals(listOf("theirs"), store.deleteUnreadablePhotoCanvases())
        assertFalse(disk.exists("${StorageLayout.PHOTO_CANVASES}/theirs"))
        assertTrue(disk.exists("${StorageLayout.PHOTO_CANVASES}/mine/${CanvasRepository.GRID}"))
        assertTrue(disk.exists("${StorageLayout.PHOTO_CANVASES}/.staged.new"), "staging is the repository's sweep")
    }

    /** The iOS BackupRules mirror (eng D11): every never-backed-up folder is excluded, and photo files are sealed. */
    @Test
    fun everyPhotoDerivedPathIsOutOfBackupsAndSealed() {
        val store = SealedFileStore(disk, KeyCipher(7))
        for (f in folders) assertTrue(disk.isExcludedFromBackup(f), "$f is backed up")
        for (name in listOf(CanvasRepository.GRID, CanvasRepository.SAVE, CanvasRepository.VIEW, CanvasRepository.RECORD, CanvasRepository.SOURCE, CanvasRepository.THUMB, CanvasRepository.PLAY)) {
            val path = "${StorageLayout.PHOTO_CANVASES}/p9/$name"
            store.mkdirs("${StorageLayout.PHOTO_CANVASES}/p9")
            store.writeAtomic(path, secret)
            assertContentEquals(SealedFileStore.MAGIC, disk.read(path)!!.copyOfRange(0, 4), "$name isn't sealed")
        }
    }
}
