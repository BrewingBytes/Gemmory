package com.brewingbytes.gemmory.app

import com.brewingbytes.gemmory.ads.AdsOffAccess
import com.brewingbytes.gemmory.ads.PlayerAccess
import com.brewingbytes.gemmory.bundled.TodaysPicks
import com.brewingbytes.gemmory.collections.CollectionBook
import com.brewingbytes.gemmory.completion.CompletionHooks
import com.brewingbytes.gemmory.completion.TimelapseShares
import com.brewingbytes.gemmory.compose.res.Res
import com.brewingbytes.gemmory.copy.Words
import com.brewingbytes.gemmory.photo.FaceFinder
import com.brewingbytes.gemmory.photo.IosPhotoDecoder
import com.brewingbytes.gemmory.photo.VisionFaceFinder
import com.brewingbytes.gemmory.photo.PhotoDecoder
import com.brewingbytes.gemmory.play.CanvasStore
import com.brewingbytes.gemmory.play.PlayHooks
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.remote.RemoteShelf
import com.brewingbytes.gemmory.share.ProgressShareSession
import com.brewingbytes.gemmory.storage.DefaultsStore
import com.brewingbytes.gemmory.storage.FileStore
import com.brewingbytes.gemmory.storage.IosFileStore
import com.brewingbytes.gemmory.storage.KeyValueStore
import com.brewingbytes.gemmory.storage.PhotoCipher
import com.brewingbytes.gemmory.storage.SealedFileStore
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.storage.toByteArray
import com.brewingbytes.gemmory.streak.StreakSource
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import org.jetbrains.compose.resources.ExperimentalResourceApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfURL
import kotlin.time.Clock

/**
 * The iOS shell's [PlatformServices] (iOS Stage 2, eng D6), built once per process by `MainViewController`. Files live
 * in Application Support (the photo canvases, ledger and remote cache excluded from backup, [StorageLayout.neverBackedUp])
 * and the cache in Caches; the key-value files are `NSUserDefaults` suites of the same names as Android's. Services
 * whose stage hasn't come are the ones in `NotYetOnIos.kt`.
 */
@OptIn(ExperimentalForeignApi::class)
class IosServices(cipher: PhotoCipher) : PlatformServices {
    private val stores = mutableMapOf<String, KeyValueStore>()

    override fun keyValue(name: String): KeyValueStore {
        // On iOS first_run is a file under telemetry/, which can be kept out of backup (StorageLayout.neverBackedUp);
        // it comes with the T56 funnel. A suite is always backed up, so none may stand in for it.
        require(StorageLayout.Kept.PrefsFile(name) !in StorageLayout.neverBackedUp) { "$name is never backed up: not a defaults suite on iOS" }
        return stores.getOrPut(name) { DefaultsStore(name) }
    }

    /** Application Support, with the photo canvases sealed to this phone (eng D11). */
    val sealedFiles = SealedFileStore(
        IosFileStore(
            directory(NSApplicationSupportDirectory),
            StorageLayout.neverBackedUp.filterIsInstance<StorageLayout.Kept.Folder>().map { it.path },
        ),
        cipher,
    )

    override val files: FileStore = sealedFiles

    /** Caches is never backed up, and iOS may clear it when space runs low (the photo flow's draft lives here). */
    override val cache: FileStore = IosFileStore(directory(NSCachesDirectory))

    /**
     * The launch sweep (eng D11), before anything lists the canvases: photo canvases this phone can't open (copied
     * from another one), the picker's leftovers in `tmp/` and the time-lapse exports in `Caches/timelapse`.
     */
    fun sweepAtLaunch() {
        val unreadable = sealedFiles.deleteUnreadablePhotoCanvases()
        // Counted, never named: a canvas id carries no photo, but one non-fatal per launch is enough to see it happen.
        if (unreadable.isNotEmpty()) reporter.report(IllegalStateException("deleted ${unreadable.size} photo canvases sealed to another phone"))
        cache.deleteRecursive(TIMELAPSE_CACHE)
        val tmp = NSTemporaryDirectory()
        NSFileManager.defaultManager.contentsOfDirectoryAtPath(tmp, error = null).orEmpty().forEach {
            NSFileManager.defaultManager.removeItemAtPath(tmp + it as String, error = null)
        }
    }

    /** Logged to the console until Crashlytics with CrashKiOS (Stage 2, a later PR, eng D15). */
    override val reporter: NonFatalReporter = NonFatalReporter.Logcat

    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    /**
     * The app's language is the bundle's (design system → iOS → Language): `preferredLocalizations` picks one of
     * `CFBundleLocalizations`, our eleven and English. iOS restarts the app when the player changes it in Settings,
     * so it's read once.
     */
    private val shown: Words = loadWords(NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String ?: "en")

    override fun words(): Words = shown

    /** Firebase Analytics under UMP consent comes in a later Stage 2 PR (eng D15). */
    override val analytics: Analytics = Analytics.None

    private val dayClock = DayClock(::nowMillis, ::timeZone)

    override val store: CanvasStore = CanvasStore(
        files = files,
        scope = appScope,
        writer = Dispatchers.IO.limitedParallelism(1),
        bundledGrid = { picture -> resource("files/${picture.asset}") },
        encodes = NoTimelapses,
        reporter = reporter,
        analytics = analytics,
        dayClock = dayClock,
        words = ::shown,
    )

    override val remote: RemoteShelf = NoRemoteShelf

    override val todays: TodaysPicks = NoTodaysPicks

    override val collections: CollectionBook = NoCollections

    override val streak: StreakSource = NoStreak(dayClock::today)

    /** No ads or billing until Stage 3 (T66): Android's ads-off mode (#203). */
    val adsOff = AdsOffAccess(files, dayClock, appScope, reporter)

    override val access: PlayerAccess = adsOff

    override val progress: PlayerProgress = NoProgress

    /** `CGImageSource`, upright and at most the asked long edge; the picker's `tmp/` copy is deleted once decoded. */
    override val photos: PhotoDecoder = IosPhotoDecoder()

    /** Vision on the phone, 1 s budget, failure = no face (design D4). */
    override val faces: FaceFinder = VisionFaceFinder { reporter }

    override val play: PlayHooks = NoPlayHooks

    override val timelapses: TimelapseShares = NoTimelapses

    override val completion: CompletionHooks = NoCompletionHooks

    override fun progressSharing(): ProgressShareSession = NoProgressShare

    private companion object {
        /** Exported MP4s and feed cuts under Caches (Stage 2, the encoder PR), swept at launch like Android's cacheDir. */
        const val TIMELAPSE_CACHE = "timelapse"

        fun directory(which: ULong): String =
            NSSearchPathForDirectoriesInDomains(which, NSUserDomainMask, true).first() as String

        /** A file the Compose resources put in the app bundle ([Res.getUri] is synchronous). A missing one is a packaging bug. */
        @OptIn(ExperimentalResourceApi::class)
        fun resource(path: String): ByteArray {
            val url = NSURL.URLWithString(Res.getUri(path)) ?: error("no uri for $path")
            return NSData.dataWithContentsOfURL(url)?.toByteArray() ?: error("$path isn't in the app bundle")
        }

        /**
         * [tag]'s words over English, read synchronously before the first frame (eng D23). A tag the bundle names in
         * another form ("pt_BR") is read as ours ("pt-BR"); one we don't ship falls back to English.
         */
        fun loadWords(tag: String): Words {
            val ours = tag.replace('_', '-')
            val read = { path: String -> resource("files/$path").decodeToString() }
            return runCatching { Words.load(ours, read) }.getOrElse { Words.load("en", read) }
        }
    }
}
