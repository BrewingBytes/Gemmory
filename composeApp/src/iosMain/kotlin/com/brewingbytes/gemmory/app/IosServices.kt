package com.brewingbytes.gemmory.app

import androidx.compose.ui.graphics.ImageBitmap
import com.brewingbytes.gemmory.ads.AdsOffAccess
import com.brewingbytes.gemmory.ads.ConsentForms
import com.brewingbytes.gemmory.ads.IosConsent
import com.brewingbytes.gemmory.ads.NoConsentForms
import com.brewingbytes.gemmory.ads.PlayerAccess
import com.brewingbytes.gemmory.bundled.BundledPictures
import com.brewingbytes.gemmory.bundled.TodaysPicks
import com.brewingbytes.gemmory.collections.CollectionBook
import com.brewingbytes.gemmory.completion.CompletionHooks
import com.brewingbytes.gemmory.completion.TimelapseShares
import com.brewingbytes.gemmory.compose.res.Res
import com.brewingbytes.gemmory.copy.Words
import com.brewingbytes.gemmory.photo.FaceFinder
import com.brewingbytes.gemmory.photo.IosPhotoDecoder
import com.brewingbytes.gemmory.photo.PhotoDecoder
import com.brewingbytes.gemmory.photo.VisionFaceFinder
import com.brewingbytes.gemmory.play.CanvasStore
import com.brewingbytes.gemmory.play.FlushGrace
import com.brewingbytes.gemmory.play.IosFlushGrace
import com.brewingbytes.gemmory.play.PlayHooks
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.policy.FirstRunAsk
import com.brewingbytes.gemmory.policy.WhereFoundAnswer
import com.brewingbytes.gemmory.remote.NsUrlRemoteSource
import com.brewingbytes.gemmory.remote.RemoteCatalogs
import com.brewingbytes.gemmory.remote.RemoteKeys
import com.brewingbytes.gemmory.remote.RemotePictures
import com.brewingbytes.gemmory.remote.RemoteShelf
import com.brewingbytes.gemmory.render.decodeImage
import com.brewingbytes.gemmory.share.EncodeCanceller
import com.brewingbytes.gemmory.share.ProgressShareSession
import com.brewingbytes.gemmory.storage.CanvasRef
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
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.telemetry.AnalyticsSink
import com.brewingbytes.gemmory.telemetry.ConsentFirst
import com.brewingbytes.gemmory.telemetry.FileFirstRun
import com.brewingbytes.gemmory.telemetry.IosCrashlyticsReporter
import com.brewingbytes.gemmory.telemetry.IosFirebaseAnalytics
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import com.brewingbytes.gemmory.telemetry.PlayerTier
import com.brewingbytes.gemmory.timelapse.EncodeManager
import com.brewingbytes.gemmory.timelapse.IosArtAssets
import com.brewingbytes.gemmory.timelapse.IosVideoEncoder
import com.brewingbytes.gemmory.timelapse.NsEncodeFiles
import kotlin.random.Random
import kotlin.time.Clock
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfURL

/**
 * The iOS shell's [PlatformServices] (iOS Stage 2, eng D6), built once per process by `MainViewController`. Files live
 * in Application Support (the photo canvases, ledger and remote cache excluded from backup, [StorageLayout.neverBackedUp])
 * and the cache in Caches; the key-value files are `NSUserDefaults` suites of the same names as Android's. Services
 * whose stage hasn't come are the ones in `NotYetOnIos.kt`.
 *
 * Firebase (Stage 2, eng D15) as on Android: [crashlytics] sends crashes and non-fatals, [analyticsSink] events under
 * the UMP consent from [consentForms]. The Swift shell passes them only in builds that send (`GemmoryApp.swift`);
 * otherwise both log to the console, as Android's debug builds log to Logcat.
 */
@OptIn(ExperimentalForeignApi::class)
class IosServices(
    cipher: PhotoCipher,
    private val background: BackgroundEncodes = NoBackgroundEncodes,
    consentForms: ConsentForms = NoConsentForms,
    crashlytics: Boolean = false,
    analyticsSink: AnalyticsSink? = null,
    /**
     * UI tests only (`-first-run`): this launch is a fresh install's first, whatever is on the disk ([FileFirstRun]),
     * and T56 counts analytics consent as granted.
     */
    private val forceFirstRun: Boolean = false,
) : PlatformServices {
    private val stores = mutableMapOf<String, KeyValueStore>()

    override fun keyValue(name: String): KeyValueStore {
        // On iOS first_run is a file under telemetry/, which is kept out of backup (StorageLayout.FIRST_RUN_FILE,
        // [firstRun]). A suite is always backed up, so none may stand in for it.
        require(StorageLayout.Kept.PrefsFile(name) !in StorageLayout.neverBackedUp) { "$name is never backed up: not a defaults suite on iOS" }
        return stores.getOrPut(name) { DefaultsStore(name) }
    }

    /** Application Support, with the photo canvases sealed to this phone (eng D11). */
    val sealedFiles = SealedFileStore(
        IosFileStore(
            directory(NSApplicationSupportDirectory),
            StorageLayout.iosNeverBackedUp,
        ),
        cipher,
    )

    override val files: FileStore = sealedFiles

    val cachesDir = directory(NSCachesDirectory)

    /** Caches is never backed up, and iOS may clear it when space runs low (the photo flow's draft lives here). */
    override val cache: FileStore = IosFileStore(cachesDir)

    /**
     * The launch sweep (eng D11), before anything lists the canvases: photo canvases this phone can't open (copied
     * from another one), the picker's leftovers in `tmp/` and the time-lapse exports in `Caches/timelapse`.
     */
    fun sweepAtLaunch() {
        val unreadable = sealedFiles.deleteUnreadablePhotoCanvases()
        // Counted, never named: a canvas id carries no photo, but one non-fatal per launch is enough to see it happen.
        if (unreadable.isNotEmpty()) reporter.report(IllegalStateException("deleted ${unreadable.size} photo canvases sealed to another phone"))
        cache.deleteRecursive(TIMELAPSE_CACHE)
        IosShareSheet.FOLDERS.forEach(cache::deleteRecursive)
        val tmp = NSTemporaryDirectory()
        NSFileManager.defaultManager.contentsOfDirectoryAtPath(tmp, error = null).orEmpty().forEach {
            NSFileManager.defaultManager.removeItemAtPath(tmp + it as String, error = null)
        }
    }

    /** Crashlytics with CrashKiOS where the build sends (eng D15, design D17: always on), the console otherwise. */
    override val reporter: NonFatalReporter = NonFatalReporter.forBuild(crashlytics) { IosCrashlyticsReporter.start() }

    /**
     * The launch funnel (T46) and T56's question: whether this install is fresh is read here, before anything of the
     * launch writes a canvas, the streak or the marker. The clock and the marker wait for the first foreground
     * ([onFirstForeground]). With `-first-run` the old funnel and inventory go first, so a UI test gets a fresh install's
     * (T56's photo canvas is earned once per inventory).
     */
    val firstRun: FileFirstRun = run {
        if (forceFirstRun) listOf(StorageLayout.FIRST_RUN_FILE, StorageLayout.INVENTORY).forEach(files::delete)
        FileFirstRun(files, keyValue(StorageLayout.Prefs.NEW_PLAYER), keyValue(StorageLayout.Prefs.STREAK), forceFirstRun, reporter)
    }

    override val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    /**
     * The app's language is the bundle's (design system → iOS → Language): `preferredLocalizations` picks one of
     * `CFBundleLocalizations`, our eleven and English. iOS restarts the app when the player changes it in Settings,
     * so it's read once.
     */
    private val shown: Words = loadWords(NSBundle.mainBundle.preferredLocalizations.firstOrNull() as? String ?: "en")

    override fun words(): Words = shown

    /** UMP consent (R3-7): Firebase Analytics' Consent Mode, Settings' Privacy choices, and the ads' at Stage 3. */
    val consent = IosConsent(consentForms, keyValue(StorageLayout.Prefs.CONSENT))

    /**
     * Firebase Analytics under UMP consent where the build sends, the console otherwise (#12). Nothing reaches it
     * before the saved consent does ([ConsentFirst], eng D6), which is applied at once; later changes follow.
     */
    override val analytics: Analytics = ConsentFirst(Analytics.forBuild(analyticsSink != null) { IosFirebaseAnalytics(analyticsSink!!) })
        .also { it.consent(consent.consentMode.value) }

    private val dayClock = DayClock(::nowMillis, ::timeZone)

    /**
     * Remote pictures (#43) over `NSURLSession` (Stage 2, T65): Android's shelf in common code, cached in Application
     * Support's `remote/` (never backed up). iOS build numbers aren't versionCodes, so it reads the catalog as an app
     * that knows every field ([RemoteCatalogs.ALL_FIELDS_APP]). No keepsake is earned before collections (Stage 4).
     */
    val remotePictures = RemotePictures(
        files = files,
        source = NsUrlRemoteSource(),
        keys = RemoteKeys.PRODUCTION,
        appVersion = RemoteCatalogs.ALL_FIELDS_APP,
        reservedIds = BundledPictures.ALL.map { it.id }.toSet(),
        clock = dayClock,
        scope = appScope,
        io = Dispatchers.IO.limitedParallelism(1),
        reporter = reporter,
    )

    override val store: CanvasStore = CanvasStore(
        files = files,
        scope = appScope,
        writer = Dispatchers.IO.limitedParallelism(1),
        bundledGrid = { picture -> resource("files/${picture.asset}") },
        remote = remotePictures,
        // The store calls the encodes (Start over, Delete, a placement), which are made after it from the store.
        encodes = object : EncodeCanceller {
            override suspend fun cancelAndClear(ref: CanvasRef) = encodes.cancelAndClear(ref)

            override fun onPlaced(ref: CanvasRef) = encodes.onPlaced(ref)
        },
        reporter = reporter,
        analytics = analytics,
        dayClock = dayClock,
        words = ::shown,
    )

    override val remote: RemoteShelf = remotePictures

    override val todays: TodaysPicks = NoTodaysPicks

    override val collections: CollectionBook = NoCollections

    override val streak: StreakSource = NoStreak(dayClock::today)

    /** No ads or billing until Stage 3 (T66): Android's ads-off mode (#203). */
    val adsOff = AdsOffAccess(files, dayClock, appScope, reporter)

    override val access: PlayerAccess = adsOff

    init {
        // Consent Mode v2 from the UMP result, on every change (R3-7); the saved one was applied above.
        appScope.launch { consent.consentMode.collect { analytics.consent(it) } }
        // The `tier` user property (1.0.7, analytics D22), again on every entitlement and consent change, since
        // ConsentFirst drops it until consent is applied.
        appScope.launch {
            combine(access.entitlements, consent.consentMode) { e, _ -> e }.collect { e ->
                analytics.userProperty(AnalyticsEvent.TIER, PlayerTier.of(e).param)
            }
        }
    }

    override val progress: PlayerProgress = NoProgress

    /** `CGImageSource`, upright and at most the asked long edge; the picker's `tmp/` copy is deleted once decoded. */
    override val photos: PhotoDecoder = IosPhotoDecoder()

    /** Vision on the phone, 1 s budget, failure = no face (design D4). */
    override val faces: FaceFinder = VisionFaceFinder { reporter }

    /** `first_gem` from the launch funnel (T46); no share landing (Stage 5) or streak day (Stage 4) yet. */
    override val play: PlayHooks = object : PlayHooks {
        override fun takeSharedToast(ref: CanvasRef): String? = null

        override fun firstGem(nowMillis: Long): Long? = firstRun.gemPlaced(nowMillis)

        override fun dayPlayed(): Boolean = false

        override fun finished(canvasKey: String) = Unit
    }

    /**
     * The time-lapses (Stage 2, T65): the shared `EncodeManager` in `Caches/timelapse`, frames drawn by the shared
     * `FrameArt` and composited by Skia into AVAssetWriter ([IosVideoEncoder]), the background around them in Swift.
     */
    val encodes = IosEncodes(
        manager = EncodeManager(
            files = NsEncodeFiles(cachesDir),
            scope = appScope,
            backend = { request, partialOf -> IosVideoEncoder(request, partialOf, ::artAssets, cachesDir) },
            canvasExists = { ref -> store.repository.exists(ref) },
            reporter = reporter,
            analytics = analytics,
            language = { shown.tag },
        ),
        background = background,
        sourceOf = { ref ->
            val repository = store.repository
            if (repository.hasSource(ref)) ({ files.read(repository.sourcePath(ref)) }) else null
        },
        scope = appScope,
        title = { shown.text("share_making") },
    )

    private val appIcon: ImageBitmap? by lazy { runCatching { decodeImage(resource("files/share/app_icon.png")) }.getOrNull() }

    /** The frame's faces, words and icon in the app's language, made per encode attempt. */
    private fun artAssets() = IosArtAssets(shown) { appIcon }

    override val timelapses: TimelapseShares = encodes

    /**
     * T56 ("Where did you find Gemmory?") over the launch funnel, asked only with analytics consent, and its photo
     * canvas from the ads-off inventory. No streak log before Stage 4, so a first finish is read from the canvases alone.
     */
    override val completion: CompletionHooks = object : CompletionHooks {
        override fun whereFoundDue(): Boolean = firstRun.whereFoundDue()

        override fun whereFoundOpen(): Boolean = firstRun.whereFoundOpen()

        override fun whereFoundShown() = firstRun.whereFoundShown()

        override fun whereFoundAnswered(answer: WhereFoundAnswer): Boolean = firstRun.whereFoundAnswered(answer)

        override fun whereFoundAsk(firstFinish: Boolean): FirstRunAsk =
            // `-first-run` stands for granted, as Android's `whereFoundConsentForTest`: a simulator in the EEA has no answer.
            firstRun.firstRunAsk(forceFirstRun || consent.consentMode.value.analyticsStorage, Random.nextLong(), firstFinish)

        override suspend fun earnCanvasOnce(earnId: String): Boolean = adsOff.earnCanvasOnce(earnId)

        override fun finishDays(): List<Long> = emptyList()
    }

    private var firstForegroundDone = false

    /**
     * The app came to the screen for the first time in this process (Android's `onFirstForeground`, T46): a fresh
     * install's clock starts and the marker is written, then `first_launch` waits for the launch's consent to settle,
     * which reaches Firebase first. Main thread; later calls do nothing.
     */
    fun onFirstForeground() {
        if (firstForegroundDone) return
        firstForegroundDone = true
        firstRun.onFirstForeground(nowMillis())
        appScope.launch {
            consent.launchSettled.first { it }
            analytics.consent(consent.consentMode.value)
            if (firstRun.launchDue()) analytics.log(AnalyticsEvent.firstLaunch)
        }
    }

    /** The canvas's `ON_STOP` save flush inside `beginBackgroundTask` (OV-5). */
    override val flushGrace: FlushGrace = IosFlushGrace(appScope)

    override fun progressSharing(): ProgressShareSession =
        IosProgressSharing(encodes, vip = { access.entitlements.value.vip }, analytics = analytics)

    private companion object {
        /** Exported MP4s and feed cuts under Caches ([EncodeManager.DIR]), swept at launch like Android's cacheDir. */
        const val TIMELAPSE_CACHE = EncodeManager.DIR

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
            return runCatching { Words.load(ours, Words.IOS_FOLDER, read) }.getOrElse { Words.load("en", Words.IOS_FOLDER, read) }
        }
    }
}
