package com.brewingbytes.gemmory

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.brewingbytes.gemmory.ads.PlayerAccess
import com.brewingbytes.gemmory.app.PlayerProgress
import com.brewingbytes.gemmory.bundled.TodaysPicks
import com.brewingbytes.gemmory.collections.CollectionBook
import com.brewingbytes.gemmory.completion.CompletionHooks
import com.brewingbytes.gemmory.completion.TimelapseShares
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.copy.Words
import com.brewingbytes.gemmory.play.PlayHooks
import com.brewingbytes.gemmory.policy.AdRules
import com.brewingbytes.gemmory.remote.RemoteShelf
import com.brewingbytes.gemmory.share.ProgressShareSession
import com.brewingbytes.gemmory.share.ProgressSharing
import com.brewingbytes.gemmory.streak.StreakSource
import com.brewingbytes.gemmory.ui.GemRenderer
import android.app.Activity
import android.app.Application
import android.content.res.Configuration
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.brewingbytes.gemmory.achievements.Achievements
import com.brewingbytes.gemmory.achievements.GamesBackend
import com.brewingbytes.gemmory.achievements.GamesSession
import com.brewingbytes.gemmory.achievements.PlayGamesBackend
import com.brewingbytes.gemmory.ads.AdGateway
import com.brewingbytes.gemmory.app.AppGraph
import com.brewingbytes.gemmory.app.PlatformServices
import com.brewingbytes.gemmory.photo.AndroidPhotoDecoder
import com.brewingbytes.gemmory.photo.FaceFinder
import com.brewingbytes.gemmory.photo.MlKitFaceFinder
import com.brewingbytes.gemmory.photo.PhotoDecoder
import com.brewingbytes.gemmory.ads.AdMobGateway
import com.brewingbytes.gemmory.ads.AndroidAdSpots
import com.brewingbytes.gemmory.ads.ResumedActivity
import com.brewingbytes.gemmory.ads.ConsentManager
import com.brewingbytes.gemmory.ads.Interstitials
import com.brewingbytes.gemmory.ads.Monetization
import com.brewingbytes.gemmory.ads.NoAds
import com.brewingbytes.gemmory.ads.isLocked
import com.brewingbytes.gemmory.audio.MusicController
import com.brewingbytes.gemmory.ads.PictureUnlocks
import com.brewingbytes.gemmory.billing.BillingBackends
import com.brewingbytes.gemmory.billing.BillingRepository
import com.brewingbytes.gemmory.bundled.BundledPictures
import com.brewingbytes.gemmory.bundled.title
import com.brewingbytes.gemmory.bundled.TodaysPictures
import com.brewingbytes.gemmory.collections.CollectionPrefs
import com.brewingbytes.gemmory.collections.Collections
import android.os.SystemClock
import com.brewingbytes.gemmory.copy.LiveStrings
import com.brewingbytes.gemmory.copy.strings
import com.brewingbytes.gemmory.converter.CanvasSize
import com.brewingbytes.gemmory.play.CanvasStore
import com.brewingbytes.gemmory.play.CanvasSummary
import com.brewingbytes.gemmory.play.PlayStreak
import com.brewingbytes.gemmory.play.STREAK_PREFS
import com.brewingbytes.gemmory.policy.Achievement
import com.brewingbytes.gemmory.policy.AchievementCodec
import com.brewingbytes.gemmory.policy.AchievementRules
import com.brewingbytes.gemmory.policy.Cover
import com.brewingbytes.gemmory.policy.DayClock
import com.brewingbytes.gemmory.policy.DayKind
import com.brewingbytes.gemmory.policy.FirstRunAsk
import com.brewingbytes.gemmory.policy.WhereFoundAnswer
import com.brewingbytes.gemmory.policy.DayPlayed
import com.brewingbytes.gemmory.policy.EntitlementCache
import com.brewingbytes.gemmory.policy.EntitlementCodec
import com.brewingbytes.gemmory.policy.GameEvent
import com.brewingbytes.gemmory.policy.PlayGamesTurn
import com.brewingbytes.gemmory.policy.ReferrerParse
import com.brewingbytes.gemmory.policy.ReminderCanvas
import com.brewingbytes.gemmory.policy.ReminderReason
import com.brewingbytes.gemmory.policy.StreakHistoryCodec
import com.brewingbytes.gemmory.reminder.ReminderJob
import com.brewingbytes.gemmory.reminder.ReminderNotifier
import com.brewingbytes.gemmory.reminder.ReminderPicture
import com.brewingbytes.gemmory.reminder.ReminderPrefs
import com.brewingbytes.gemmory.reminder.ReminderScheduler
import com.brewingbytes.gemmory.reminder.Reminders
import com.brewingbytes.gemmory.reminder.SystemReminderAlarm
import com.brewingbytes.gemmory.reminder.SystemReminderComponents
import com.brewingbytes.gemmory.remote.HttpRemoteSource
import com.brewingbytes.gemmory.remote.RemoteKeys
import com.brewingbytes.gemmory.remote.RemotePictures
import com.brewingbytes.gemmory.remote.RemoteSource
import com.brewingbytes.gemmory.review.PlayReviewGateway
import com.brewingbytes.gemmory.review.ReviewGateway
import com.brewingbytes.gemmory.review.ReviewPrefs
import com.brewingbytes.gemmory.review.Reviews
import com.brewingbytes.gemmory.save.Decoded
import com.brewingbytes.gemmory.save.GridCodec
import com.brewingbytes.gemmory.storage.AndroidFileStore
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.settings.AppSettings
import com.brewingbytes.gemmory.storage.FileStateStore
import com.brewingbytes.gemmory.storage.FileStore
import com.brewingbytes.gemmory.storage.KeyValueStore
import com.brewingbytes.gemmory.storage.SharedPrefsStore
import com.brewingbytes.gemmory.storage.LoadResult
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.streak.StreakView
import com.brewingbytes.gemmory.widget.StreakWidgets
import com.brewingbytes.gemmory.telemetry.Analytics
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.telemetry.FirstRun
import com.brewingbytes.gemmory.telemetry.InstallReferrerReader
import com.brewingbytes.gemmory.share.LandingSource
import com.brewingbytes.gemmory.share.SharedLanding
import com.brewingbytes.gemmory.telemetry.PlayReferrerClient
import com.brewingbytes.gemmory.telemetry.ReferrerAnswer
import com.brewingbytes.gemmory.telemetry.ReferrerClient
import com.brewingbytes.gemmory.telemetry.ConsentFirst
import com.brewingbytes.gemmory.telemetry.CrashlyticsReporter
import com.brewingbytes.gemmory.telemetry.FirebaseAnalyticsLogger
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import com.brewingbytes.gemmory.telemetry.PLAYED_FILE
import com.brewingbytes.gemmory.telemetry.PlayerTier
import com.brewingbytes.gemmory.telemetry.PrefsDayStore
import com.brewingbytes.gemmory.timelapse.AndroidEncodes
import com.brewingbytes.gemmory.timelapse.EncodeManager
import com.brewingbytes.gemmory.timelapse.EncodeRequest
import com.brewingbytes.gemmory.timelapse.EncodeState
import com.brewingbytes.gemmory.timelapse.MediaCodecEncoder
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class GemmoryApp : Application() {
    /** Crashlytics in release builds, Logcat in debug (#12). Kinds, codes and reasons only, scrubbed of paths. */
    lateinit var reporter: NonFatalReporter
        private set

    /** Firebase Analytics under UMP consent in release builds, Logcat in debug (#12). */
    lateinit var analytics: Analytics
        private set

    /** App-scoped, so a canvas's last write finishes even after its screen and ViewModel are gone. */
    lateinit var store: CanvasStore
        private set

    /**
     * The shared app's services (iOS eng D6), built first in [onCreate]. The fields below that it holds read through to
     * it, so each service exists once; the rest move in as their screens move to shared UI.
     */
    lateinit var graph: AppGraph
        private set

    val settings: AppSettings get() = graph.settings

    /** The daily play streak (#33). */
    lateinit var streak: PlayStreak
        private set

    /** The streak with what covers a missed day (#101, O8): every streak reader goes through it. */
    lateinit var streakView: StreakView
        private set

    /** The home-screen streak widget's state and refresh (#103): it follows [streakView]. */
    lateinit var streakWidgets: StreakWidgets
        private set

    /** Play Games achievements (#49): counted on the phone, sent while the Gallery or Settings shows. */
    lateinit var achievements: Achievements
        private set

    /**
     * Play Games, set up only at its turn (T45): after the first finish, at the app's first foreground or, in the
     * session of that finish, at a gallery visit that isn't the finish's return, so its automatic sign-in never lands
     * before the first gem.
     */
    private val playGames: GamesBackend by lazy {
        if (BuildConfig.PLAY_GAMES) PlayGamesBackend(this, getString(R.string.game_services_project_id), reporter) else GamesBackend.Off
    }

    /** Play Games has had its turn in this process (T45). Until then every call is a no-op and the Settings row hides. */
    @Volatile
    private var playGamesStarted = false

    private val games = object : GamesBackend {
        override val available: Boolean get() = playGamesStarted && playGames.available

        override fun session(activity: Activity) = if (playGamesStarted) playGames.session(activity) else GamesSession.SignedOut
    }

    /** Connected tests only (T45): Play Games has had its turn in this process; false puts the process back before it. */
    @VisibleForTesting
    internal var playGamesStartedForTest: Boolean
        get() = playGamesStarted
        set(value) {
            playGamesStarted = value
        }

    /**
     * The gallery shows on a visit that isn't a fresh-finish return, with nothing pushed over it (T45): in the session
     * of the player's first finish, Play Games starts here, and a gallery that's showing sends what waited in the
     * ledger. Later sessions start it at the app's first foreground ([onFirstForeground]).
     */
    fun onGalleryVisit(finishReturn: Boolean) {
        if (!playGamesStarted && PlayGamesTurn.startNow(playGamesReady(), onGallery = true, finishReturn = finishReturn)) startPlayGames()
    }

    /** Play Games' turn has come (T45). The ledger too, so an upgrader doesn't wait for the flag to be written. */
    private fun playGamesReady(): Boolean =
        settings.playGamesReady || achievements.state.let { PlayGamesTurn.ready(it.finishes, it.unlocked) }

    private fun startPlayGames() {
        playGamesStarted = true
        if (playGames.available) achievements.resend()
    }

    /** The evening reminder (T35): Settings, the ask and the alarm. */
    lateinit var reminders: Reminders
        private set

    private lateinit var reminderNotifier: ReminderNotifier

    /** This process has run its launch update check (1.0.10). */
    var updateChecked = false

    /** The in-app review prompt (T39): Play's sheet at the 3rd, 10th and 25th finish, in every build (T52). */
    lateinit var reviews: Reviews
        private set

    /** The app is on screen (between the process's onStart and onStop): the reminder skips its evening then. */
    @Volatile
    private var foreground = false

    private var firstForegroundDone = false

    /** Connected tests only (T36): the wall time that dates drops, Today's picture and the gallery's midnight reload. */
    @VisibleForTesting
    @Volatile
    internal var testNowMillis: (() -> Long)? = null

    /** The one clock of drops, Today's picture, `day_played` and the gallery's midnight reload ([AppGraph.dayClock]). */
    val dayClock: DayClock get() = graph.dayClock

    /** What this shell hands the [graph]: today's SharedPreferences files, `filesDir`, [reporter] and the test clock. */
    private inner class AndroidServices : PlatformServices {
        private val stores = ConcurrentHashMap<String, KeyValueStore>()

        override fun keyValue(name: String): KeyValueStore = stores.getOrPut(name) { SharedPrefsStore.of(this@GemmoryApp, name) }

        override val files: FileStore by lazy { AndroidFileStore(filesDir) }

        override val cache: FileStore by lazy { AndroidFileStore(cacheDir) }

        override val photos: PhotoDecoder by lazy { AndroidPhotoDecoder(contentResolver) }

        override val faces: FaceFinder = MlKitFaceFinder { reporter }

        override val reporter: NonFatalReporter get() = this@GemmoryApp.reporter

        override val appScope: CoroutineScope get() = this@GemmoryApp.appScope

        override fun nowMillis(): Long = testNowMillis?.invoke() ?: System.currentTimeMillis()

        override fun words(): Words = strings.words

        override val analytics: Analytics get() = this@GemmoryApp.analytics

        override val store: CanvasStore get() = this@GemmoryApp.store

        override val play: PlayHooks = object : PlayHooks {
            override fun takeSharedToast(ref: CanvasRef): String? = this@GemmoryApp.sharedLanding.takeCanvasToast(ref)

            override fun firstGem(nowMillis: Long): Long? = this@GemmoryApp.firstRun.gemPlaced(nowMillis)

            override fun dayPlayed(): Boolean = this@GemmoryApp.dayPlayed.gemPlaced()

            override fun finished(canvasKey: String) {
                this@GemmoryApp.streak.played(canvasKey)
            }
        }

        override val remote: RemoteShelf get() = this@GemmoryApp.remote

        override val todays: TodaysPicks get() = this@GemmoryApp.todays

        override val collections: CollectionBook get() = this@GemmoryApp.collections

        override val streak: StreakSource get() = streakView

        override val access: PlayerAccess get() = monetization

        override val progress: PlayerProgress = object : PlayerProgress {
            override val finishes: Int get() = achievements.finishes

            override val landed: Boolean get() = firstRun.landed

            override val nudgeOn: Boolean get() = this@GemmoryApp.nudgeOn

            override fun quickOpenable(started: List<ReminderCanvas>): List<String> = this@GemmoryApp.quickOpenable(started)
        }

        override fun progressSharing(): ProgressShareSession = ProgressSharing(this@GemmoryApp)

        override val timelapses: TimelapseShares = object : TimelapseShares {
            override fun state(ref: CanvasRef): StateFlow<EncodeState> = encodes.state(ref)

            override fun share(ref: CanvasRef, pattern: Pattern, log: IntArray, title: String, watermark: Boolean) =
                encodes.share(EncodeRequest(ref, pattern, log, title, sourceFileOf(ref), watermark))

            override fun cancel(ref: CanvasRef) = encodes.cancel(ref)

            override fun acknowledge(ref: CanvasRef) = encodes.acknowledge(ref)

            override suspend fun takeKilledNotice(ref: CanvasRef): Boolean = encodes.takeKilledNotice(ref)
        }

        override val completion: CompletionHooks = object : CompletionHooks {
            override fun whereFoundDue(): Boolean = firstRun.whereFoundDue()

            override fun whereFoundOpen(): Boolean = firstRun.whereFoundOpen()

            override fun whereFoundShown() = firstRun.whereFoundShown()

            override fun whereFoundAnswered(answer: WhereFoundAnswer): Boolean = firstRun.whereFoundAnswered(answer)

            override fun whereFoundAsk(firstFinish: Boolean): FirstRunAsk {
                val granted = whereFoundConsentForTest ?: consent.consentMode.value.analyticsStorage
                return firstRun.firstRunAsk(granted, whereFoundSeedForTest ?: kotlin.random.Random.nextLong(), firstFinish)
            }

            override suspend fun earnCanvasOnce(earnId: String): Boolean = monetization.earnCanvasOnce(earnId)

            override fun finishDays(): List<Long> =
                this@GemmoryApp.streak.history().filter { it.kind == DayKind.FINISHED }.map { it.day }
        }

        // The renderer hotfix switch (R10-8) covers gallery thumbnails too.
        override fun renderGems(pattern: Pattern, cellPx: Int, placed: ((Int) -> Boolean)?): ImageBitmap =
            GemRenderer.render(pattern, cellPx, placed).asImageBitmap()
    }

    /** Today's picture (#34). */
    lateinit var todays: TodaysPictures
        private set

    /** `day_played` (T36): the local day it was last logged, in the "played" preferences (a day, no user content). */
    lateinit var dayPlayed: DayPlayed
        private set

    /** Remote pictures (#43): the signed catalog in the repo's `pictures/v1/`, checked once a day from the Gallery. */
    lateinit var remote: RemotePictures
        private set

    /** Collections (T37): progress, completion, keepsake and token. Reads the current remote, store and monetization. */
    lateinit var collections: Collections
        private set

    /** App-scoped, so an encode keeps going while the process lives, whatever screen is showing (design D8). */
    lateinit var encodes: AndroidEncodes
        private set

    /** Play Billing: entitlements, prices, purchases and restore (#8). */
    lateinit var billing: BillingRepository
        private set

    /** The daily allowance, the interstitial caps, picture unlocks and entitlements (#7). */
    lateinit var monetization: Monetization
        private set

    lateinit var consent: ConsentManager
        private set

    /** The launch funnel (T46): a fresh install's `first_launch`, `first_gem` and install referrer. */
    lateinit var firstRun: FirstRun
        private set

    /** The shared picture landing (T50): a fresh install's share link opens its picture, once. */
    lateinit var sharedLanding: SharedLanding
        private set

    lateinit var ads: AdGateway
        private set

    lateinit var interstitials: Interstitials
        private set

    /** The 1.0.7 ad spots (ad-spots.md), provided to the shared screens as LocalAdSpots. */
    lateinit var adSpots: AndroidAdSpots
        private set

    /** The Activity on screen, for the spots' videos (held weakly). */
    private lateinit var resumedActivity: ResumedActivity

    private lateinit var adMob: AdGateway

    /** The gateway in use, so the music follows a test's fake ads too (T42). */
    private lateinit var gateways: MutableStateFlow<AdGateway>

    /** Ambient music (T42). */
    lateinit var music: MusicController
        private set

    lateinit var appScope: CoroutineScope
        private set

    /**
     * Ads on (#203): `gemmory.ads.enabled` in release, on in debug unless `-Pgemmory.adsOff=true`. Off, the ad SDK never
     * starts and every reward a video would give is free. A connected test may run either ([resetMonetizationForTest]).
     */
    private var adsOn = BuildConfig.ADS_ENABLED

    /** Never counted as a cold start here: that happens at the process's first foreground (eng D11). */
    private fun newMonetization() = Monetization(
        filesDir = filesDir,
        clock = DayClock(System::currentTimeMillis) { TimeZone.currentSystemDefault() },
        unlocks = PictureUnlocks(this),
        scope = appScope,
        policy = Dispatchers.IO.limitedParallelism(1),
        entitlements = billing.entitlements,
        reporter = reporter,
        processStart = false,
        adsOn = adsOn,
        // Ad-moments C1/E8: the signed catalog's rollback switch, from the cached verified catalog (offline keeps it).
        rules = { if (::remote.isInitialized) remote.catalog()?.adRules ?: AdRules.NEW else AdRules.NEW },
        // 1.1.2 (ad-placements.md): the catalog's per-placement kill switch, from the same cached catalog.
        placementsOff = { if (::remote.isInitialized) remote.catalog()?.adsOff.orEmpty() else emptySet() },
    )

    /** The streak celebration shows (#101); a connected test that asserts the plain return chain turns it off. */
    @VisibleForTesting
    var streakCelebrations = true
        private set

    /** The gallery's streak nudge shows (#102) while the build flag allows it (O5); a connected test turns it off. */
    @VisibleForTesting
    var streakNudge = true

    /** The streak celebration is on (#101): the kill-switch flag (O5) and the test switch. */
    val celebrationsOn: Boolean get() = BuildConfig.STREAK_CELEBRATION && streakCelebrations

    /** The keep-it-alive nudge is on: the kill-switch flag (O5) and the test switch. */
    val nudgeOn: Boolean get() = BuildConfig.STREAK_CELEBRATION && streakNudge

    /**
     * Connected tests only (#33): re-reads the streak from its preferences, which a test seeded. [celebrations] false
     * leaves the new streak day uncelebrated (#101), for tests of what follows a finish.
     */
    @VisibleForTesting
    internal fun resetStreakForTest(celebrations: Boolean = true) {
        streakCelebrations = celebrations
        streakView.close()
        streak = newStreak()
        streakView = newStreakView()
    }

    /**
     * Connected tests only (#34): re-reads today's pick from its preferences, which a test cleared or seeded.
     * [enabled] false offers no picture of the day, for tests that assert which pictures are locked.
     */
    @VisibleForTesting
    internal fun resetTodaysForTest(enabled: Boolean = true) {
        todays = newTodays(enabled)
    }

    private fun newTodays(enabled: Boolean = true) = TodaysPictures(
        this,
        dayClock,
        { monetization.unlocks },
        analytics,
        enabled,
        // Read on each use, so a connected test's replaced remote pictures count (T36).
        { remote.todaysDrops() },
        // The share landing's picture, free on the day it opened (T50).
        { firstRun.sharedFree(dayClock.today()) },
    )

    private fun newRemote(
        source: RemoteSource = HttpRemoteSource(BuildConfig.REMOTE_PICTURES_URL),
        keys: List<ByteArray> = RemoteKeys.PRODUCTION,
        appVersion: Int = BuildConfig.VERSION_CODE,
    ) =
        RemotePictures(
            files = AndroidFileStore(filesDir),
            source = source,
            keys = keys,
            appVersion = appVersion,
            reservedIds = BundledPictures.ALL.map { it.id }.toSet(),
            clock = dayClock,
            scope = appScope,
            io = Dispatchers.IO.limitedParallelism(1),
            reporter = reporter,
            // Read on each use: the unlocks are replaced with the monetization in connected tests.
            earned = { if (::monetization.isInitialized) monetization.unlocks.unlocked.value else emptySet() },
        )

    private fun newCollections() = Collections(
        prefs = CollectionPrefs(getSharedPreferences(CollectionPrefs.FILE, MODE_PRIVATE)),
        catalog = { remote.catalog() },
        vip = { monetization.entitlements.value.vip },
        unlock = { monetization.unlocks.unlock(it) },
        earnToken = { monetization.earnTokenOnce(it) },
        keep = { store.keep(it) },
        keptToday = { remote.earnedToday(it) },
        today = { dayClock.today() },
        analytics = analytics,
    )

    /** Connected tests only (T37): re-reads the completed collections from their preferences, which a test cleared. */
    @VisibleForTesting
    internal fun resetCollectionsForTest() {
        collections = newCollections()
    }

    /**
     * Connected tests only (#43): remote pictures from [source] signed by [keys] (a test key, never trusted in a
     * real build), re-read from disk, which the test cleared or seeded. Call before launching MainActivity. The
     * canvas store is rebuilt to read them. No argument puts GitHub and the production key back. [appVersion] reads the
     * catalog as a later app would, for a field this build's versionCode doesn't take yet (T43's mystery before 16).
     */
    @VisibleForTesting
    internal fun resetRemoteForTest(source: RemoteSource? = null, keys: List<ByteArray> = RemoteKeys.PRODUCTION, appVersion: Int = BuildConfig.VERSION_CODE) {
        remote.pause()
        remote = if (source == null) newRemote() else newRemote(source, keys, appVersion)
        store = newStore()
        followRemoteChecks()
    }

    private var remoteChecks: Job? = null

    /** The share landing hears when a catalog check of this session ends (T50): a remote picture waits for it. */
    private fun followRemoteChecks() {
        remoteChecks?.cancel()
        val current = remote
        remoteChecks = appScope.launch { current.checksEnded.collect { if (it > 0) sharedLanding.checkEnded() } }
    }

    private fun newSharedLanding(active: Boolean) = SharedLanding(
        active = active,
        // Read on each use: a connected test replaces the funnel.
        source = object : LandingSource {
            override val referrer: String? get() = firstRun.referrer
            override val referrerRead: Boolean get() = firstRun.referrerReadDone
            override fun openable(id: String): CanvasRef? = openableRef(id)
            override fun title(ref: CanvasRef): String = sharedTitle(ref)
            override fun ended(sharedId: String?) = firstRun.landingEnded(sharedId, dayClock.today())
        },
        scope = appScope,
        serial = Dispatchers.IO.limitedParallelism(1),
        strings = LiveStrings(this),
    )

    /**
     * Connected tests only (T56): analytics consent as T56's question sees it; null (always, outside tests) reads the
     * real consent. Read by the completion's hooks, so not marked test-only.
     */
    internal var whereFoundConsentForTest: Boolean? = null

    /** Connected tests only (T56): the answers' shuffle seed, pinned so a scan or a screenshot sees one order (eng #10). */
    internal var whereFoundSeedForTest: Long? = null

    /**
     * Connected tests only (T56): a launch over cleared `first_run` preferences, as a first-run install when [fresh]
     * (its funnel begun, nothing decided yet) or as an install that isn't, which is never asked.
     */
    @VisibleForTesting
    internal fun resetFirstRunForTest(fresh: Boolean) {
        getSharedPreferences(FirstRun.FUNNEL_FILE, MODE_PRIVATE).edit(commit = true) { clear() }
        firstRun = FirstRun(
            filesDir = filesDir,
            streakPrefs = File(dataDir, "shared_prefs/$STREAK_PREFS.xml"),
            marker = getSharedPreferences(FirstRun.MARKER_FILE, MODE_PRIVATE),
            funnel = getSharedPreferences(FirstRun.FUNNEL_FILE, MODE_PRIVATE),
            forceFresh = fresh,
            reporter = reporter,
        )
        if (fresh) firstRun.onFirstForeground(dayClock.nowMillis())
    }

    /**
     * Connected tests only (T50): a share landing as on a fresh install's first launch, reading [rawReferrer] (through the
     * same parser) instead of Play's, already read; the test cleared the `first_run` preferences first. [fresh] false
     * puts back a launch that isn't fresh and never lands.
     */
    @VisibleForTesting
    internal fun resetSharedLandingForTest(rawReferrer: String?, fresh: Boolean = true) {
        firstRun = FirstRun(
            filesDir = filesDir,
            streakPrefs = File(dataDir, "shared_prefs/$STREAK_PREFS.xml"),
            marker = getSharedPreferences(FirstRun.MARKER_FILE, MODE_PRIVATE),
            funnel = getSharedPreferences(FirstRun.FUNNEL_FILE, MODE_PRIVATE),
            forceFresh = fresh,
            reporter = reporter,
        )
        if (fresh) {
            firstRun.onFirstForeground(dayClock.nowMillis())
            firstRun.referrerRead(rawReferrer)
        }
        sharedLanding = newSharedLanding(active = fresh)
        followRemoteChecks()
    }

    /** What the landing's toasts call [ref]: its title, or "a mystery picture" while it's an unfinished mystery (T43). */
    private fun sharedTitle(ref: CanvasRef): String {
        if (store.hiddenAs(ref) != null) return strings.text(R.string.shared_mystery)
        return store.titleOf(ref, store.repository.readRecord(ref))
    }

    /** A picture's canvas by id: ids are unique across bundled and remote pictures (the catalog check refuses a clash). */
    fun pictureRef(id: String): CanvasRef =
        CanvasRef(if (BundledPictures.byId(id) == null && remote.listed().any { it.id == id }) CanvasKind.REMOTE else CanvasKind.BUNDLED, id)

    /**
     * [pictureRef] for an id from outside the gallery (a rewarded sheet, later a notification): null unless it's a
     * bundled picture, a listed remote one, or a remote one already started. A dated drop before its date (T36) is
     * none of these, so a crafted or stale id can't open it.
     */
    fun openableRef(id: String): CanvasRef? {
        val ref = pictureRef(id)
        return when {
            ref.kind == CanvasKind.REMOTE || BundledPictures.byId(id) != null -> ref
            store.repository.exists(CanvasRef(CanvasKind.REMOTE, id)) -> CanvasRef(CanvasKind.REMOTE, id)
            else -> null
        }
    }

    private fun newReminders(): Reminders {
        val prefs = ReminderPrefs(getSharedPreferences(ReminderPrefs.FILE, MODE_PRIVATE))
        val scheduler = ReminderScheduler(
            prefs,
            SystemReminderAlarm(this),
            SystemReminderComponents(this),
            { dayClock.nowMillis() },
            { TimeZone.currentSystemDefault() },
        )
        return Reminders(prefs, scheduler, reminderNotifier, analytics)
    }

    private fun newReviews(gateway: ReviewGateway = PlayReviewGateway(), finishes: () -> Int = { achievements.finishes }) = Reviews(
        prefs = ReviewPrefs(getSharedPreferences(ReviewPrefs.FILE, MODE_PRIVATE)),
        gateway = gateway,
        analytics = analytics,
        finishes = finishes,
        today = dayClock::today,
    )

    /**
     * Connected tests only (T39): re-reads the review counter, which a test cleared, asks [gateway] instead of Play
     * and, given [finishes], counts those instead of the achievements ledger's. No arguments puts Play back.
     */
    @VisibleForTesting
    internal fun resetReviewsForTest(gateway: ReviewGateway = PlayReviewGateway(), finishes: (() -> Int)? = null) {
        reviews = if (finishes == null) newReviews(gateway) else newReviews(gateway, finishes)
    }

    /** Connected tests only (T35): re-reads the reminder settings from their preferences, which a test cleared or seeded. */
    @VisibleForTesting
    internal fun resetRemindersForTest() {
        reminders = newReminders()
    }

    /**
     * The evening run (T35) for the alarm set for [scheduledAt], from the reminder receiver: what's on the phone now,
     * Today's pick stored, and the post.
     */
    suspend fun runEveningReminder(scheduledAt: Long) {
        // Turned off after the alarm was handed over, or an alarm from before this field existed: nothing to do.
        if (!reminders.on.value || scheduledAt == 0L) return
        val vip = monetization.entitlements.value.vip
        val job = ReminderJob(
            clock = dayClock,
            zone = { TimeZone.currentSystemDefault() },
            check = { remote.checkForReminder() },
            canvases = { store.reminderCanvases() },
            quick = ::quickOpenable,
            todaysDrops = { remote.todaysDrops().toList() },
            pickToday = { started -> todays.pick(started, vip, remote.listed(), remote.drops(), remote::isNew) },
            streak = { streak.state() },
            // Read on the policy thread, not the inventory flow: a reminder may start the process (#102).
            cover = { Cover(vip = vip, freezes = monetization.freezes()) },
            allowed = reminderNotifier::allowed,
            foreground = { foreground },
            notify = { post -> reminderNotifier.post(post, post.pictureId?.let(::reminderPicture), vip, dayClock.today()) },
            analytics = analytics,
        )
        job.run(scheduledAt)
    }

    /** A bundled or remote picture as the notification names and draws it; null if it can't be opened now. */
    private fun reminderPicture(id: String): ReminderPicture? {
        val ref = openableRef(id) ?: return null
        BundledPictures.byId(id)?.let { picture ->
            return ReminderPicture(picture.title(strings), BundledPictures.canvasSizeOf(id)) {
                (GridCodec.decode(assets.open(SharedResources.file(picture.asset)).use { it.readBytes() }) as? Decoded.Ok)?.value?.pattern
            }
        }
        val listed = remote.listed().firstOrNull { it.id == id }
        val title = store.titleOf(ref, store.repository.readRecord(ref))
        // An unfinished mystery (T43) is never named or drawn in the reminder.
        val mystery = store.hiddenAs(ref) != null
        return ReminderPicture(title, listed?.size, mystery) {
            store.pattern(ref) ?: (store.repository.load(ref) as? LoadResult.Loaded)?.grid?.pattern
        }
    }

    /**
     * Where a reminder tap goes (T35; design system, navigation map): a drop or Today's picture opens its canvas while
     * it's still today's and free, or open anyway; a streak or almost-finished canvas opens while it exists unfinished.
     * Null sends the player to the gallery with no message: after midnight, withdrawn, no longer free, or a crafted id.
     */
    suspend fun reminderTarget(reason: ReminderReason, pictureId: String?, canvasKey: String?, day: Long): CanvasRef? {
        if (day != dayClock.today()) return null
        return when (reason) {
            ReminderReason.DROP, ReminderReason.TODAY -> pictureTarget(pictureId)
            // The streak's target is the nudge's (#102): a canvas, or else Today's or a Quick picture.
            ReminderReason.STREAK -> if (canvasKey != null) canvasTarget(canvasKey) else pictureTarget(pictureId)
            ReminderReason.ALMOST_FINISHED -> canvasTarget(canvasKey)
        }
    }

    /** A picture a reminder names: open while it's still today's and free, or open anyway. */
    private suspend fun pictureTarget(pictureId: String?): CanvasRef? {
        val ref = pictureId?.let(::openableRef) ?: return null
        val vip = monetization.entitlements.value.vip
        val started = store.isStarted(ref)
        val catalogLocked = BundledPictures.byId(ref.id)?.locked ?: remote.listed().firstOrNull { it.id == ref.id }?.locked ?: true
        val free = todays.isFreeToday(ref) || todays.isToday(ref, vip)
        return ref.takeIf { free || !isLocked(catalogLocked, ref.id, monetization.unlocks.unlocked.value, monetization.entitlements.value, started, monetization.adsOn) }
    }

    /** A canvas a reminder names: while it exists unfinished. */
    private suspend fun canvasTarget(canvasKey: String?): CanvasRef? {
        val ref = canvasKey?.let(CanvasStore::refOfReminderKey) ?: return null
        return ref.takeIf { store.repository.exists(it) && !store.isFinished(it) }
    }

    /**
     * The Quick pictures a tap opens now without a video (free, unlocked, started, today's free picture or drop, all for
     * VIP), unfinished, in catalog order (#102): the streak nudge's and the streak reminder's fallback. [started]: the
     * canvases on the phone ([CanvasStore.reminderCanvases]). Reads the catalog, so off the main thread.
     */
    fun quickOpenable(started: List<ReminderCanvas>): List<String> {
        val canvases = started.filter { it.pictureId != null }.associateBy { it.pictureId }
        val unlocked = monetization.unlocks.unlocked.value
        val entitlements = monetization.entitlements.value
        val free = todays.freeToday()
        val bundled = BundledPictures.ALL.filter { BundledPictures.canvasSizeOf(it.id) == CanvasSize.QUICK }.map { it.id to it.locked }
        // A collection's keepsake (T37) isn't in the gallery until it's earned.
        val listed = remote.listed().filter { it.size == CanvasSize.QUICK && it.rewardOf == null }.map { it.id to it.locked }
        return (bundled + listed).filter { (id, locked) ->
            val canvas = canvases[id]
            canvas?.finished != true && (id in free || !isLocked(locked, id, unlocked, entitlements, canvas != null, monetization.adsOn))
        }.map { it.first }
    }

    private fun newStore() = CanvasStore(
        files = AndroidFileStore(filesDir),
        scope = appScope,
        writer = storeWriter,
        nowMillis = SystemClock::elapsedRealtime,
        bundledGrid = { picture -> assets.open(SharedResources.file(picture.asset)).use { it.readBytes() } },
        encodes = encodes,
        reporter = reporter,
        analytics = analytics,
        remote = remote,
        achievements = { achievements.record(it) },
        dayClock = dayClock,
        words = { strings.words },
    )

    /** A photo canvas's cropped photo as a file (the time-lapse encoder reads it so), or null for any other canvas. */
    fun sourceFileOf(ref: CanvasRef): File? = store.repository.takeIf { it.hasSource(ref) }?.let { File(filesDir, it.sourcePath(ref)) }

    private val storeWriter = Dispatchers.IO.limitedParallelism(1)

    private fun newStreak() = PlayStreak(
        context = this,
        clock = dayClock,
        analytics = analytics,
        history = FileStateStore(AndroidFileStore(filesDir), StorageLayout.STREAK_HISTORY, StreakHistoryCodec::encode, StreakHistoryCodec::decode, reporter::report),
        scope = appScope,
        resolve = { monetization.streakDay(it) },
        resolveRepair = { monetization.repairStreak(it) },
    ) { achievements.record(GameEvent.StreakDay(it)) }

    private fun newStreakView() =
        StreakView(streak, dayClock, billing.entitlements, monetization.inventory, appScope).also(streakWidgets::follow)

    private fun newAchievements(backend: GamesBackend, ids: (Achievement) -> String = { getString(achievementId(it)) }) = Achievements(
        store = FileStateStore(AndroidFileStore(filesDir), StorageLayout.ACHIEVEMENTS, AchievementCodec::encode, AchievementCodec::decode, reporter::report),
        backend = backend,
        ids = ids,
        scope = appScope,
        worker = Dispatchers.IO.limitedParallelism(1),
    )

    /**
     * Connected tests only (#49): achievements sent to [backend] (a fake games client) under [ids] (the real ones are
     * blank until Play Console is set up), re-read from their file, which the test cleared or seeded. No argument puts
     * the build's backend and ids back.
     */
    @VisibleForTesting
    internal fun resetAchievementsForTest(backend: GamesBackend? = null, ids: ((Achievement) -> String)? = null) {
        achievements = if (backend == null) newAchievements(games) else newAchievements(backend, ids ?: { getString(achievementId(it)) })
        watchPlayGamesTurn()
    }

    private var playGamesTurnWatch: Job? = null

    /**
     * Play Games' turn (T45) comes with the first finish, or at once for an upgrader with a finish or an achievement:
     * the backed-up flag follows the current ledger (a connected test replaces it).
     */
    private fun watchPlayGamesTurn(after: Job? = null) {
        playGamesTurnWatch?.cancel()
        val current = achievements
        playGamesTurnWatch = appScope.launch {
            after?.join()
            current.changes.collect {
                val state = current.state
                if (PlayGamesTurn.ready(state.finishes, state.unlocked)) settings.markPlayGamesReady()
            }
        }
    }

    /** Each canvas's first finished day, for the streak log's one-time backfill (#101, E4): day to canvas. */
    private suspend fun firstFinishes(): List<Pair<Long, String>> {
        val (pictures, photos) = store.summaries()
        return (pictures + photos).filterIsInstance<CanvasSummary.Playable>().mapNotNull { summary ->
            summary.firstFinishedDay?.let { it to CanvasStore.reminderKey(summary.ref) }
        }
    }

    /** Every canvas finished on the phone, for the one-time achievements backfill (founder, 2026-10-18). */
    private suspend fun finishedOnPhone(): List<GameEvent.Finished> {
        val (pictures, photos) = store.summaries()
        return (pictures + photos).filterIsInstance<CanvasSummary.Playable>().filter { it.state.isFinished }.map {
            val pattern = it.state.pattern
            GameEvent.Finished(it.size ?: AchievementRules.sizeOf(pattern.width, pattern.height), it.ref.kind == CanvasKind.PHOTO)
        }
    }

    /**
     * Connected tests only (#32): runs the ads on [ads] (AdMob by default) and re-reads the ledger and the unlocks from
     * disk, so a test that cleared them starts with today's grace unused. Call before launching MainActivity. Not a
     * cold start: the ads ledger's session state is left as it is. The replaced instance is closed.
     */
    @VisibleForTesting
    internal fun resetMonetizationForTest(ads: AdGateway = adMob, adsOn: Boolean = true) {
        this.adsOn = adsOn
        this.ads = if (adsOn) ads else NoAds
        gateways.value = ads
        monetization.close()
        monetization = newMonetization()
        newAdSpots()
        // The streak view follows the inventory's freezes (#102): point it at the new instance's.
        streakView.close()
        streakView = newStreakView()
    }

    /** The spots and the interstitial check, on the current [ads] and [monetization] (1.0.7). */
    private fun newAdSpots() {
        adSpots = AndroidAdSpots(monetization, ads, resumedActivity::current, analytics, CoroutineScope(SupervisorJob() + Dispatchers.Main))
        interstitials = Interstitials(
            monetization,
            ads,
            { ref -> encodes.state(ref).value },
            analytics,
            adSpots::takeBonusWatched,
            preparePrices = { billing.loadPrices() },
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun newMusic() = MusicController(
        context = this,
        settings = settings,
        reporter = reporter,
        adShowing = gateways.flatMapLatest { it.fullScreen },
        exporting = encodes.encoding,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    )

    /** An achievement's Play Console id resource (games-ids.xml, named as Play Console exports them). */
    private fun achievementId(achievement: Achievement): Int = when (achievement) {
        Achievement.FIRST_SPARKLE -> R.string.achievement_first_sparkle
        Achievement.QUICK_STUDY -> R.string.achievement_quick_study
        Achievement.STEADY_HANDS -> R.string.achievement_steady_hands
        Achievement.THE_LONG_EVENING -> R.string.achievement_the_long_evening
        Achievement.YOUR_OWN_GEM -> R.string.achievement_your_own_gem
        Achievement.SHOW_AND_TELL -> R.string.achievement_show_and_tell
        Achievement.WORK_IN_PROGRESS -> R.string.achievement_work_in_progress
        Achievement.TRAY_REGULAR -> R.string.achievement_tray_regular
        Achievement.GALLERY_WALL -> R.string.achievement_gallery_wall
        Achievement.PHOTO_ALBUM -> R.string.achievement_photo_album
        Achievement.A_WEEK_OF_GEMS -> R.string.achievement_a_week_of_gems
        Achievement.A_MONTH_OF_GEMS -> R.string.achievement_a_month_of_gems
    }

    /** The language the app last showed (T49), so a configuration change only relabels when it really changed. */
    private var shownLanguage: String? = null

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::reminders.isInitialized && strings.locale.toLanguageTag() != shownLanguage) relabel()
    }

    /** Words outside the activity follow the app's language: the reminder channel's name and the streak widget. */
    private fun relabel() {
        shownLanguage = strings.locale.toLanguageTag()
        reminders.relabel()
        streakWidgets.relabel()
    }

    override fun onCreate() {
        super.onCreate()
        SharedResources.assets = assets
        reporter = NonFatalReporter.forBuild(BuildConfig.FIREBASE) {
            CrashlyticsReporter.scrubCrashes()
            CrashlyticsReporter(FirebaseCrashlytics.getInstance())
        }
        graph = AppGraph(AndroidServices())
        analytics = ConsentFirst(Analytics.forBuild(BuildConfig.FIREBASE) { FirebaseAnalyticsLogger(FirebaseAnalytics.getInstance(this)) })
        // The saved consent reaches Firebase before anything can log (eng D6): a reminder or reboot may start the app in
        // the background and log at once. Later changes follow below.
        consent = ConsentManager(this, reporter, adsOn)
        analytics.consent(consent.consentMode.value)
        // Before anything below writes a canvas, the achievements or the streak: is this a fresh install (T46)?
        firstRun = FirstRun(
            filesDir = filesDir,
            streakPrefs = File(dataDir, "shared_prefs/$STREAK_PREFS.xml"),
            marker = getSharedPreferences(FirstRun.MARKER_FILE, MODE_PRIVATE),
            funnel = getSharedPreferences(FirstRun.FUNNEL_FILE, MODE_PRIVATE),
            reporter = reporter,
        )
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        encodes = EncodeManager(
            cacheDir = cacheDir,
            scope = scope,
            backend = { request, partialOf -> MediaCodecEncoder(this, request, partialOf) },
            canvasExists = { ref -> store.repository.exists(ref) },
            reporter = reporter,
            analytics = analytics,
            language = { strings.locale.language },
        )
        appScope = scope
        // Only a fresh install's first launch lands on a share link's picture (T50). A first session that ended before
        // its landing did (swiped away on the consent form, say) leaves the raw referrer behind: it goes now.
        sharedLanding = newSharedLanding(active = firstRun.freshDisk)
        if (!firstRun.freshDisk && firstRun.referrer != null) firstRun.landingEnded(null, dayClock.today())
        readInstallReferrer()
        remote = newRemote()
        store = newStore()
        followRemoteChecks()
        billing = BillingRepository(
            backend = BillingBackends.create(this, reporter),
            cache = EntitlementCache(
                System::currentTimeMillis,
                FileStateStore(graph.files, StorageLayout.LEDGER_ENTITLEMENTS, EntitlementCodec::encode, EntitlementCodec::decode, reporter::report),
            ),
            scope = scope,
            worker = Dispatchers.IO.limitedParallelism(1),
            analytics = analytics,
        )
        monetization = newMonetization()
        streakWidgets = StreakWidgets(this, appScope, analytics, dayClock::millisUntilNextDay)
        streak = newStreak()
        streakView = newStreakView()
        todays = newTodays()
        collections = newCollections()
        dayPlayed = DayPlayed(dayClock, PrefsDayStore(this, PLAYED_FILE))
        achievements = newAchievements(games)
        // Consent Mode v2 from the UMP result, on every change (R3-7); the saved one was applied above.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch { consent.consentMode.collect { analytics.consent(it) } }
        // The `tier` user property (1.0.7, analytics D22): set again on every entitlement and consent change, since
        // ConsentFirst drops it until consent is applied.
        CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            combine(monetization.entitlements, consent.consentMode) { e, _ -> e }.collect { e ->
                analytics.userProperty(AnalyticsEvent.TIER, PlayerTier.of(e).param)
            }
        }
        // Interstitial loads use the Activity on screen (T34), held weakly.
        val resumed = ResumedActivity().also(::registerActivityLifecycleCallbacks)
        resumedActivity = resumed
        adMob = AdMobGateway(this, consent, resumed, CoroutineScope(SupervisorJob() + Dispatchers.Main))
        ads = if (adsOn) adMob else NoAds
        newAdSpots()
        gateways = MutableStateFlow(ads)
        music = newMusic()
        reminderNotifier = ReminderNotifier(this)
        reminders = newReminders()
        reviews = newReviews()
        // Every start re-arms the alarm, since a force-stop clears it (T35).
        reminders.reschedule()
        // The first session ends on the first foreground after ≥ 30 min in the background (eng D6). Billing asks Play
        // on every foreground, the first one being the cold start (eng E6).
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                foreground = true
                if (!firstForegroundDone) {
                    firstForegroundDone = true
                    onFirstForeground()
                }
                monetization.onForeground()
                billing.onForeground()
                music.setForeground(true)
                streakWidgets.onForeground()
            }

            override fun onStop(owner: LifecycleOwner) {
                foreground = false
                monetization.onBackground()
                music.setForeground(false)
            }
        })
    }

    /**
     * A fresh install reads Play's install referrer once, from process start (T46, eng O-E3): it's read on the phone,
     * so it needs no consent, and it's kept there for T50. `-Pgemmory.fakeReferrer` stands in for Play in debug builds.
     */
    private fun readInstallReferrer() {
        if (!firstRun.referrerDue()) return
        val client = if (BuildConfig.FAKE_REFERRER.isNotEmpty()) ReferrerClient { ReferrerAnswer.Ok(BuildConfig.FAKE_REFERRER) } else PlayReferrerClient(this)
        appScope.launch(Dispatchers.IO) {
            val raw = InstallReferrerReader(client, reporter).read()
            firstRun.referrerRead(raw)
            sharedLanding.referrerRead()
            if (BuildConfig.DEBUG) Log.i("Gemmory", "install referrer ${ReferrerParse.parse(raw)}")
        }
    }

    /**
     * The process came to the screen for the first time (T35, eng D11). Only now does it count as a cold start for the
     * first session, and only now does the achievements backfill run, so a reminder, reboot or update that starts the
     * process in the background does none of it. Play Games starts here only once its turn has come (T45).
     */
    private fun onFirstForeground() {
        // The launch funnel starts before the backfills below write anything (T46); first_launch waits for consent.
        firstRun.onFirstForeground(dayClock.nowMillis())
        appScope.launch {
            consent.launchSettled.first { it }
            // The settled choice reaches Firebase first: the main-thread collector below may not have run yet, and an
            // event sent while onCreate's not-yet-answered mode is applied would be dropped (and never retried).
            analytics.consent(consent.consentMode.value)
            if (firstRun.launchDue()) analytics.log(AnalyticsEvent.firstLaunch)
        }
        monetization.onProcessStart()
        // A per-app language picked while the app was closed (T49): the reminder channel and the widget take it now.
        relabel()
        // Past the first finish, Play Games starts with the app (T45, founder: as early as allowed); before it, a fresh
        // install sees nothing of it until a gallery visit after that finish.
        if (PlayGamesTurn.startAtLaunch(playGamesReady())) startPlayGames()
        val streakNow = streakView.refresh().shown
        watchPlayGamesTurn(after = achievements.backfill { finishedOnPhone() to streakNow })
        appScope.launch { streak.backfill(::firstFinishes) }
    }
}
