package com.brewingbytes.gemmory.storage

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iOS storage seams (Stage 2, eng D7/D8): the same contract as Android's `AndroidFileStore` and `SharedPrefsStore`. */
@OptIn(ExperimentalForeignApi::class)
class IosStoresTest {
    private val root = NSTemporaryDirectory() + "stores-" + NSUUID().UUIDString
    private val suite = "com.brewingbytes.gemmory.test-" + NSUUID().UUIDString

    @AfterTest
    fun cleanUp() {
        NSFileManager.defaultManager.removeItemAtPath(root, error = null)
        NSUserDefaults.standardUserDefaults.removePersistentDomainForName(suite)
    }

    @Test
    fun writesAreAtomicAndLeaveNoTempFile() {
        val store = IosFileStore(root)
        store.mkdirs("canvases/bundled/cat")
        store.writeAtomic("canvases/bundled/cat/progress", byteArrayOf(1, 2, 3))
        store.writeAtomic("canvases/bundled/cat/progress", byteArrayOf(4, 5))
        assertContentEquals(byteArrayOf(4, 5), store.read("canvases/bundled/cat/progress"))
        assertEquals(listOf("progress"), store.list("canvases/bundled/cat"))
        store.writeAtomic("canvases/bundled/cat/empty", ByteArray(0))
        assertContentEquals(ByteArray(0), store.read("canvases/bundled/cat/empty"))
    }

    @Test
    fun aWriteNeedsItsFolder() {
        val e = assertFailsWith<FileStoreException> { IosFileStore(root).writeAtomic("nowhere/file", byteArrayOf(1)) }
        assertFalse(e.diskFull)
    }

    @Test
    fun filesAndFoldersAsAndroidSeesThem() {
        val store = IosFileStore(root)
        assertNull(store.read("missing"))
        assertTrue(store.mkdirs("a/b"))
        assertTrue(store.isDirectory("a/b"))
        assertNull(store.read("a/b"), "a folder isn't a file")
        assertFalse(store.delete("a/b"), "delete is for files")
        store.writeAtomic("a/b/z", byteArrayOf(1))
        store.writeAtomic("a/b/y", byteArrayOf(2))
        assertEquals(listOf("y", "z"), store.list("a/b"))
        store.copy("a/b/z", "a/b/x")
        assertContentEquals(byteArrayOf(1), store.read("a/b/x"))
        assertTrue(store.delete("a/b/x"))
        assertTrue(store.list("missing").isEmpty())
        assertTrue(store.deleteRecursive("a"))
        assertFalse(store.exists("a"))
        assertTrue(store.deleteRecursive("a"), "nothing left is success")
    }

    @Test
    fun moveDirRefusesAnExistingTarget() {
        val store = IosFileStore(root)
        store.mkdirs("canvases/photo/.p1.new")
        store.writeAtomic("canvases/photo/.p1.new/grid", byteArrayOf(9))
        store.moveDir("canvases/photo/.p1.new", "canvases/photo/p1")
        assertContentEquals(byteArrayOf(9), store.read("canvases/photo/p1/grid"))
        store.mkdirs("canvases/photo/.p2.new")
        assertFailsWith<FileStoreException> { store.moveDir("canvases/photo/.p2.new", "canvases/photo/p1") }
    }

    @Test
    fun pathsStayInsideTheStore() {
        val store = IosFileStore(root)
        assertFailsWith<IllegalArgumentException> { store.read("../etc/passwd") }
        assertFailsWith<IllegalArgumentException> { store.read("/etc/passwd") }
        assertFailsWith<IllegalArgumentException> { store.read("") }
    }

    @Test
    fun neverBackedUpFoldersStayExcludedEvenWhenRecreated() {
        // What IosServices passes: the shared list's folders, plus telemetry/ for the launch funnel (T46, first_run).
        val folders = StorageLayout.iosNeverBackedUp
        assertEquals(StorageLayout.neverBackedUp.filterIsInstance<StorageLayout.Kept.Folder>().map { it.path } + StorageLayout.TELEMETRY, folders)
        val store = IosFileStore(root, folders)
        for (f in folders) assertTrue(store.isExcludedFromBackup(f), f)
        assertFalse(store.isExcludedFromBackup(StorageLayout.BUNDLED_CANVASES.also { store.mkdirs(it) }), "bundled progress is backed up")

        // "Delete all photo canvases", then the next photo canvas's staging folder.
        store.deleteRecursive(StorageLayout.PHOTO_CANVASES)
        store.mkdirs("${StorageLayout.PHOTO_CANVASES}/.p1.new")
        assertTrue(store.isExcludedFromBackup(StorageLayout.PHOTO_CANVASES))

        // The funnel's file goes where backup can't reach it, even when its folder was deleted first.
        store.deleteRecursive(StorageLayout.TELEMETRY)
        store.mkdirs(StorageLayout.TELEMETRY)
        store.writeAtomic(StorageLayout.FIRST_RUN_FILE, byteArrayOf(1))
        assertTrue(store.isExcludedFromBackup(StorageLayout.TELEMETRY))
    }

    @Test
    fun defaultsKeepEachTypeAndReadBackInANewInstance() {
        val prefs = DefaultsStore("settings", suite)
        prefs.edit {
            putBoolean("sound", false)
            putInt("music_volume", 40)
            putLong("first_gem_at", 1_796_299_200_000L)
            putString("highlight", "glow")
            putStringSet("seen", setOf("b", "a"))
        }
        val again = DefaultsStore("settings", suite)
        assertEquals(false, again.getBoolean("sound", true))
        assertEquals(40, again.getInt("music_volume", 0))
        assertEquals(1_796_299_200_000L, again.getLong("first_gem_at", 0))
        assertEquals("glow", again.getString("highlight", null))
        assertEquals(setOf("a", "b"), again.getStringSet("seen", null))
        assertEquals(setOf("sound", "music_volume", "first_gem_at", "highlight", "seen"), again.keys)
        assertEquals(7, again.getInt("missing", 7))
        assertFalse(again.contains("AppleLanguages"), "only the suite's own values")
    }

    @Test
    fun defaultsRemoveAndClear() {
        val prefs = DefaultsStore("hints", suite)
        prefs.edit {
            putBoolean("a", true)
            putBoolean("b", true)
        }
        prefs.edit { remove("a") }
        assertFalse(prefs.contains("a"))
        prefs.edit {
            clear()
            putBoolean("c", true)
        }
        assertEquals(setOf("c"), prefs.keys)
        assertEquals(setOf("c"), DefaultsStore("hints", suite).keys)
    }
}
