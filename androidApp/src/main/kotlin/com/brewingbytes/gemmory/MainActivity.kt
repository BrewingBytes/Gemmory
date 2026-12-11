package com.brewingbytes.gemmory

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import com.brewingbytes.gemmory.ads.LocalAdSpots
import com.brewingbytes.gemmory.copy.LocalWords
import com.brewingbytes.gemmory.policy.AdMoment
import com.brewingbytes.gemmory.policy.CanvasLeave
import com.brewingbytes.gemmory.policy.Inventory
import com.brewingbytes.gemmory.ads.ReturnAd
import com.brewingbytes.gemmory.ads.AdBreak
import com.brewingbytes.gemmory.ads.GalleryBanner
import com.brewingbytes.gemmory.policy.AdPlacement
import com.brewingbytes.gemmory.ads.RewardedIntroSheet
import com.brewingbytes.gemmory.gallery.result
import com.brewingbytes.gemmory.app.LocalAppGraph
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.brewingbytes.gemmory.review.ReviewPrefs
import com.brewingbytes.gemmory.update.AppUpdates
import com.brewingbytes.gemmory.update.PlayUpdateGateway
import com.google.android.play.core.install.model.ActivityResult as PlayUpdateResult
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.brewingbytes.gemmory.R
import com.brewingbytes.gemmory.copy.strings
import com.brewingbytes.gemmory.achievements.SendAchievementsWhileShown
import com.brewingbytes.gemmory.ads.RewardTarget
import com.brewingbytes.gemmory.ads.RewardedEvent
import com.brewingbytes.gemmory.ads.RewardedSheet
import com.brewingbytes.gemmory.ads.RewardedViewModel
import com.brewingbytes.gemmory.billing.AdsReminderClose
import com.brewingbytes.gemmory.billing.AdsReminderSheet
import com.brewingbytes.gemmory.billing.BillingCopy
import com.brewingbytes.gemmory.billing.PaywallScreen
import com.brewingbytes.gemmory.billing.PricesUi
import com.brewingbytes.gemmory.billing.subscriptionPage
import com.brewingbytes.gemmory.converter.PhotoFlowRules
import com.brewingbytes.gemmory.converter.PreviewPrimary
import com.brewingbytes.gemmory.gallery.INVENTORY_TAG
import com.brewingbytes.gemmory.gallery.VIP_ACTION_TAG
import com.brewingbytes.gemmory.policy.Membership
import com.brewingbytes.gemmory.policy.Products
import com.brewingbytes.gemmory.policy.Allowance
import com.brewingbytes.gemmory.policy.EarnSource
import com.brewingbytes.gemmory.policy.GalleryReturn
import com.brewingbytes.gemmory.policy.Item
import com.brewingbytes.gemmory.policy.ReturnInterruption
import com.brewingbytes.gemmory.policy.WheelPrize
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.telemetry.CanvasEntry
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.brewingbytes.gemmory.completion.CompletionScreen
import com.brewingbytes.gemmory.completion.CompletionViewModel
import com.brewingbytes.gemmory.completion.isFresh
import com.brewingbytes.gemmory.completion.left
import com.brewingbytes.gemmory.gallery.GalleryScreen
import com.brewingbytes.gemmory.gallery.GalleryViewModel
import com.brewingbytes.gemmory.gallery.tileTag
import com.brewingbytes.gemmory.nav.BackStack
import com.brewingbytes.gemmory.nav.Route
import com.brewingbytes.gemmory.photo.CropScreen
import com.brewingbytes.gemmory.photo.PhotoFlowViewModel
import com.brewingbytes.gemmory.photo.PhotoNav
import com.brewingbytes.gemmory.photo.PreviewScreen
import com.brewingbytes.gemmory.photo.SizeScreen
import com.brewingbytes.gemmory.play.CanvasSummary
import com.brewingbytes.gemmory.play.PlayScreen
import com.brewingbytes.gemmory.play.PlayViewModel
import com.brewingbytes.gemmory.reminder.AskResult
import com.brewingbytes.gemmory.reminder.NotificationPermission
import com.brewingbytes.gemmory.reminder.ReminderAskSheet
import com.brewingbytes.gemmory.reminder.ReminderTap
import com.brewingbytes.gemmory.reminder.Reminders
import com.brewingbytes.gemmory.settings.HowToPlayScreen
import com.brewingbytes.gemmory.settings.MEMBERSHIP_TAG
import com.brewingbytes.gemmory.settings.SettingsScreen
import com.brewingbytes.gemmory.ui.GemmoryTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.media.AudioManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.brewingbytes.gemmory.game.MusicRules
import com.brewingbytes.gemmory.gallery.locked
import com.brewingbytes.gemmory.play.CanvasStore
import com.brewingbytes.gemmory.share.LandingUi
import com.brewingbytes.gemmory.share.ShareIntents
import com.brewingbytes.gemmory.streak.RepairActions
import com.brewingbytes.gemmory.streak.STREAK_REPAIR_TAG
import com.brewingbytes.gemmory.streak.StreakCelebration
import com.brewingbytes.gemmory.streak.StreakDayViewModel
import com.brewingbytes.gemmory.streak.StreakScreen
import com.brewingbytes.gemmory.streak.StreakViewModel
import com.brewingbytes.gemmory.widget.StreakWidget
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    /** Shared since iOS Stage 1c (T64), like the gallery's. */
    private val photoFlow: PhotoFlowViewModel by viewModels {
        viewModelFactory { initializer { PhotoFlowViewModel(app.graph, createSavedStateHandle()) } }
    }
    /** Shared since iOS Stage 1c (T64): built from the app's [com.brewingbytes.gemmory.app.AppGraph], as `graphViewModel` does. */
    private val gallery: GalleryViewModel by viewModels {
        viewModelFactory { initializer { GalleryViewModel(app.graph, createSavedStateHandle()) } }
    }
    /** Shared since iOS Stage 1c (T64), like the canvas's. */
    private val completion: CompletionViewModel by viewModels {
        viewModelFactory { initializer { CompletionViewModel(app.graph, createSavedStateHandle()) } }
    }
    private val rewarded: RewardedViewModel by viewModels()
    private val streakDay: StreakDayViewModel by viewModels()
    private val streakScreen: StreakViewModel by viewModels()

    /** The canvas's ViewModel (PlayScreen's), closed here when a reminder tap leaves an open canvas. */
    private val play: PlayViewModel by viewModels {
        viewModelFactory { initializer { PlayViewModel(app.graph, createSavedStateHandle()) } }
    }
    private val app: GemmoryApp get() = application as GemmoryApp

    /**
     * Play's update flow (1.0.10) reports here. Backing out of a forced update closes the app; it asks again at the
     * next launch.
     */
    private val updateLauncher: ActivityResultLauncher<IntentSenderRequest> = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val close = updates.onResult(ok = result.resultCode == RESULT_OK, failed = result.resultCode == PlayUpdateResult.RESULT_IN_APP_UPDATE_FAILED)
        if (close) finish()
    }

    /** The launch update check (1.0.10): the catalog's minimum forces Play's full-screen update. */
    private val updates: AppUpdates by lazy {
        AppUpdates(
            gateway = PlayUpdateGateway(this, updateLauncher),
            prefs = ReviewPrefs(getSharedPreferences(ReviewPrefs.FILE, MODE_PRIVATE)),
            analytics = app.analytics,
            installed = BuildConfig.VERSION_CODE,
            required = { withContext(Dispatchers.IO) { app.remote.catalog()?.minAndroidVersionCode } },
            today = app.dayClock::today,
        )
    }

    /** The streak celebration is on (#101): the build's kill switch (O5), and a connected test's own switch. */
    private fun celebrations() = app.celebrationsOn

    /** An evening reminder was tapped (T35): routed once the screen is up. */
    // By reference: the same notification tapped again while the first tap is handled is a new tap (T35).
    private var reminderTap by mutableStateOf<ReminderTap?>(null, referentialEqualityPolicy())

    /** The home-screen streak widget was tapped (#103): the streak screen opens over the gallery. */
    private var widgetTap by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Made now, from the graph (T64): the activity's default factory can't build a shared ViewModel, so anything
        // that asks the activity's store for it before the canvas first composes (connected tests do) finds this one.
        play.hashCode()
        enableEdgeToEdge()
        // UMP on the first launch (EEA only, before any ad request); later launches only refresh the status.
        if (savedInstanceState == null) app.consent.onLaunch(this)
        // A tap that started the activity; after a rotation it was handled already.
        if (savedInstanceState == null) reminderTap = ReminderTap.of(intent)
        if (savedInstanceState == null) widgetTap = StreakWidget.isTap(intent)
        // The volume keys move the music while it plays (T42), and the ringer otherwise.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.music.playing.collect { volumeControlStream = if (it) AudioManager.STREAM_MUSIC else AudioManager.USE_DEFAULT_STREAM_TYPE }
            }
        }
        setContent {
            // The shared services (iOS eng D6) for every screen below, shared or not.
            // The 1.0.7 ad spots (ad-spots.md) for the shared screens.
            CompositionLocalProvider(LocalAppGraph provides app.graph, LocalAdSpots provides app.adSpots) {
                GemmoryTheme {
                    // Saved state, so the screen survives rotation and the process being killed in the background.
                    val stack = rememberSaveable(saver = BackStack.saver) { BackStack() }
                    App(stack)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // A forced update the player left half-way is resumed (Play requires it); only after this launch's check.
        if (app.updateChecked) lifecycleScope.launch { updates.onResume() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ReminderTap.of(intent)?.let { reminderTap = it }
        if (StreakWidget.isTap(intent)) widgetTap = true
    }

    @Composable
    private fun App(stack: BackStack) {
        val flow by photoFlow.state.collectAsStateWithLifecycle()
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            // Cancelled: back to the gallery with no message (design D4).
            if (uri != null) photoFlow.onPhotoPicked(uri.toString())
        }
        val pickPhoto = {
            photoFlow.onDecodeMessageShown()
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }

        LaunchedEffect(flow.nav) {
            when (val nav = flow.nav) {
                null -> return@LaunchedEffect
                PhotoNav.OpenCrop -> stack.push(Route.Crop)
                is PhotoNav.Started -> {
                    // Back from the new canvas lands on My Photos, where its tile is.
                    gallery.selectTab(1)
                    stack.started(nav.ref)
                }
                PhotoNav.Lost -> stack.dropPhotoFlow()
            }
            photoFlow.onNavHandled()
        }

        val allowance by app.monetization.allowance.collectAsStateWithLifecycle()
        val unlocked by app.monetization.unlocks.unlocked.collectAsStateWithLifecycle()
        val entitlements by app.monetization.entitlements.collectAsStateWithLifecycle()
        val membership by app.billing.membership.collectAsStateWithLifecycle()
        val firstSessionOver by app.monetization.firstSessionOver.collectAsStateWithLifecycle()
        val notice by app.billing.notice.collectAsStateWithLifecycle()
        val inventory by app.monetization.inventory.collectAsStateWithLifecycle()

        // Where TalkBack focus goes back to when the paywall closes: what opened it.
        var paywallTrigger by rememberSaveable { mutableStateOf<String?>(null) }
        // Where the paywall's purchase counts as started (1.0.9): `ads_reminder` when the sheet's VIP row opened it.
        var paywallSource by rememberSaveable { mutableStateOf(AnalyticsEvent.PAYWALL) }

        /**
         * "VIP", Membership and the rewarded sheet's VIP texts (design D3, D6): the paywall, or Play's subscription
         * page for a VIP, whom the paywall never shows. [source] is `paywall_shown`'s (1.0.6).
         */
        fun openVip(trigger: String?, source: String) {
            if (entitlements.vip || membership == Membership.VIP_UNCONFIRMED) {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, subscriptionPage(packageName, entitlements.plan)))
                } catch (_: ActivityNotFoundException) {
                }
                return
            }
            paywallTrigger = trigger
            paywallSource = if (source == AnalyticsEvent.ADS_REMINDER) AnalyticsEvent.ADS_REMINDER else AnalyticsEvent.PAYWALL
            app.billing.purchaseHandled()
            app.billing.loadPrices()
            stack.push(Route.Paywall)
            app.analytics.log(AnalyticsEvent.paywallShown(source))
        }

        // Billing's one-time gallery line: taken when the gallery is up, kept while it stays up.
        var galleryNotice by rememberSaveable { mutableStateOf<String?>(null) }
        // The reminder's "Reminders on" line (T35, plan-design-review D12) uses the same place, once.
        val reminderLine by app.reminders.onLine.collectAsStateWithLifecycle()
        val reminderMinutes by app.reminders.minutes.collectAsStateWithLifecycle()
        LaunchedEffect(stack.top == Route.Gallery, reminderLine) {
            if (stack.top == Route.Gallery && reminderLine) {
                galleryNotice = strings.text(R.string.reminder_on_line, Reminders.timeLabel(this@MainActivity, reminderMinutes))
                app.reminders.onLineShown()
            }
        }
        LaunchedEffect(stack.top == Route.Gallery, notice) {
            val n = notice
            if (stack.top != Route.Gallery) {
                galleryNotice = null
            } else if (n != null) {
                galleryNotice = BillingCopy(strings).notice(n)
                app.billing.noticeShown(n)
            }
        }

        val top = stack.top
        val scope = rememberCoroutineScope()
        // The interstitial check runs only once the player has left a just-finished picture's completion screen
        // (design doc Ad rules): never on the canvas, never before or during Share.
        var previous by remember { mutableStateOf<Route?>(null) }
        // The reminder ask (T35): its attempt (1 or 2) while the sheet shows. One interruption per return to the
        // gallery: the ask, else Play's review sheet (T39), else the interstitial check.
        var reminderAsk by rememberSaveable { mutableStateOf<Int?>(null) }
        // Play's review flow is running (T39): the music chip waits for it like for the ask.
        var reviewing by remember { mutableStateOf(false) }
        // The rewarded interstitial's intro (1.0.7, DR-D13) is the return's ad: up while it shows.
        var intro by rememberSaveable { mutableStateOf(false) }
        // The "Don't want ads?" sheet (1.0.9, ads-reminder.md): up while it shows, with the reward line it leads with.
        var adsReminder by rememberSaveable { mutableStateOf(false) }
        var adsReminderLead by rememberSaveable { mutableStateOf<String?>(null) }
        val words = LocalWords.current
        // The fresh finish whose return chain waits behind its streak celebration (#101), as a canvas key.
        var pendingChain by rememberSaveable { mutableStateOf<String?>(null) }
        // This gallery visit is the return from a fresh finish (T45): saved, so a rotation or a restored process on
        // that return doesn't count as a new visit and give Play Games its turn under the return's interruption.
        var finishReturn by rememberSaveable { mutableStateOf(false) }
        // Back from an unfinished canvas (ad-moments eng E4): what the canvas knew, read before it closed, for the
        // gallery's leave check. Not saved: a rotation or process death in between drops that one ad moment.
        var pendingLeave by remember { mutableStateOf<Pair<CanvasRef, CanvasLeave>?>(null) }
        // This gallery visit's leave check showed an ad or the intro (E10): Play Games' turn, the late celebration and
        // Today's gift popup wait, one interruption per visit. Saved like finishReturn.
        var leaveAdReturn by rememberSaveable { mutableStateOf(false) }
        // The leave check is deciding (policy-thread calls): Today's gift popup waits so the ad can't land on it.
        var leaveChecking by remember { mutableStateOf(false) }
        // The pop-up ad may still show (E9): this Activity is resumed and the gallery is on top.
        val galleryOnTop = { stack.top == Route.Gallery && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        // 1.1.2 (ad-placements.md): the halfway break, its ad played in the app scope like the intro's.
        val adBreak = remember {
            object : AdBreak {
                override suspend fun due(ref: CanvasRef) = app.interstitials.halfwayDue(ref)

                override fun play(ref: CanvasRef) {
                    val canvasOnTop = { (stack.top as? Route.Canvas)?.ref == ref && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
                    app.appScope.launch { app.interstitials.playHalfway(this@MainActivity, ref, canvasOnTop) }
                }
            }
        }
        // The gallery banner (1.1.2): Free players, while the catalog leaves it on.
        var bannerOn by remember { mutableStateOf(false) }
        LaunchedEffect(top == Route.Gallery, entitlements.adsRemoved) {
            bannerOn = false
            if (top != Route.Gallery || !app.monetization.placementOn(AdPlacement.BANNER)) return@LaunchedEffect
            // Only once consent allows ads and the SDK is up (a cold start's first gallery comes before that).
            app.ads.start()
            withTimeoutOrNull(BANNER_WAIT_MS) { while (!app.ads.canRequestAds()) delay(500) }
            bannerOn = app.ads.canRequestAds()
        }
        // Done (or back) on a fresh completion (#101): the new streak day's celebration takes its place, once the
        // finish's day is resolved (bounded); otherwise the gallery as before.
        val leaveCompletion: (Route.Completion) -> Unit = { route ->
            if (!completion.fresh.isFresh(route) || !celebrations()) {
                stack.popToGallery()
            } else {
                scope.launch {
                    withTimeoutOrNull(SETTLE_MS) { app.streak.settled() }
                    if (stack.top != route) return@launch
                    if (app.streak.pendingCelebration() != null) stack.celebrate(route.ref, freshExit = true) else stack.popToGallery()
                }
            }
        }
        val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            app.reminders.askAnswered(if (granted) AskResult.GRANTED else AskResult.DENIED_SYSTEM)
        }
        // Remote pictures (#43): nothing downloads during play. A check still running stops; the next Gallery visit retries.
        LaunchedEffect(top is Route.Canvas) {
            if (top is Route.Canvas) app.remote.pause()
            // Nor do ads (ad-moments E6): the gallery's preload stops wanting more while a canvas is open.
            if (top is Route.Canvas) app.interstitials.onCanvasOpened()
            // The first music plays when the first canvas opens, never on the cold-opened gallery (T42, D24).
            if (top is Route.Canvas) app.music.canvasOpened()
        }
        // The return to the gallery after a fresh finish: at most one interruption.
        suspend fun returnChain(ref: CanvasRef) {
            // A return that completes a collection (T37, plan-design-review D7) has no interruption: the ask and
            // the interstitial wait for the next eligible finish, and the gallery brings the row into view.
            val summaries = app.store.summaries()
            app.collections.settle(summaries.first)
            val reward = ref.kind != CanvasKind.PHOTO && app.collections.takeRewardReturn(ref.id)
            val attempt = app.reminders.onLeftFreshFinish(ask = !reward)
            // Pictures and photo canvases alike: the player's first finish may well be a photo.
            app.reviews.onFreshFinish {
                (summaries.first + summaries.second).mapNotNull { it as? CanvasSummary.Playable }.filter { it.state.isFinished }.map { it.firstFinishedDay }
            }
            val review = if (attempt == null && !reward) app.reviews.due() else null
            val interruption = GalleryReturn.choose(askDue = attempt != null, reviewDue = review != null, reward = reward)
            // Why the ad didn't get this return (ad-moments F4, eng E11): another interruption had the slot.
            when {
                reward -> app.interstitials.skippedFor(ref, AdMoment.LEAVE_FRESH_COMPLETION, "collection_reward")
                interruption == ReturnInterruption.REMINDER_ASK -> app.interstitials.skippedFor(ref, AdMoment.LEAVE_FRESH_COMPLETION, "reminder_ask")
                interruption == ReturnInterruption.REVIEW -> app.interstitials.skippedFor(ref, AdMoment.LEAVE_FRESH_COMPLETION, "review")
                else -> Unit
            }
            when (interruption) {
                ReturnInterruption.REMINDER_ASK -> attempt?.let {
                    app.reminders.askShown(it)
                    reminderAsk = it
                }
                // Outside this effect, so leaving the gallery doesn't cancel Play's flow.
                ReturnInterruption.REVIEW -> review?.let {
                    reviewing = true
                    scope.launch {
                        try {
                            app.reviews.request(this@MainActivity, it)
                        } finally {
                            reviewing = false
                        }
                    }
                }
                ReturnInterruption.INTERSTITIAL ->
                    if (app.interstitials.onLeftFreshCompletion(this@MainActivity, ref, galleryOnTop) == ReturnAd.INTRO) {
                        // Counted here, once: a rotation while the intro is up doesn't count it again (review).
                        app.interstitials.introShown()
                        intro = true
                    }
                ReturnInterruption.NONE -> Unit
            }
            // Every other return releases the completion's ad state: the rewarded interstitial stops reloading, and a
            // watched bonus can't block a later exit from the same canvas (review).
            if (interruption != ReturnInterruption.INTERSTITIAL) app.interstitials.leftWithoutAd(ref)
        }

        // G9: a celebration not shown (the process died on the completion screen, or Play again left it): in full when
        // the finish was under 30 minutes ago, else the chip's flame lights up once. The day counted either way.
        fun celebrateLate() {
            if (!celebrations()) return
            val pending = app.streak.pendingCelebration() ?: return
            val ref = CanvasStore.refOfReminderKey(pending.canvas)
            if (ref != null && app.dayClock.nowMillis() - pending.finishedAt < LATE_CELEBRATION_MS) {
                stack.push(Route.StreakDay(ref, freshExit = false))
            } else {
                app.streak.takeCelebration()
                gallery.igniteStreakChip()
            }
        }
        LaunchedEffect(top) {
            val left = previous
            previous = top
            // Left the celebration some other way than its buttons (a widget or reminder tap): it's over, and a share
            // card still being made is dropped (#104).
            if (left is Route.StreakDay && top !is Route.StreakDay) streakDay.done()
            if (top is Route.Completion && completion.fresh.isFresh(top)) app.interstitials.onFreshCompletion()
            // A rotation restores the completion as a still route; the tracker keeps it fresh (it isn't "leaving").
            val leftFresh = left is Route.Completion && left != top && completion.fresh.left(left)
            // T56's row or thanks line stays with the completion it was asked on.
            if (left is Route.Completion && (top as? Route.Completion)?.ref != left.ref) completion.leftCompletion(left.ref)
            if (top != Route.Gallery) {
                finishReturn = false
                leaveAdReturn = false
            }
            // Back from an unfinished canvas onto the gallery (E4); any other way off a canvas drops it.
            val leave = pendingLeave?.takeIf { (ref, _) -> left is Route.Canvas && left.ref == ref && top == Route.Gallery }
            if (top !is Route.Canvas) pendingLeave = null
            // Leaving the first gallery session ends the share landing (T50): a canvas opened by hand, Settings, anything.
            if (left == Route.Gallery && top != Route.Gallery) app.sharedLanding.leftGallery()
            when {
                // A new streak day (#101): the celebration is part of the exit, and the return chain waits for the
                // gallery (G6), after Continue or after the streak screen closes. Saved, so a rotation keeps it (O6).
                leftFresh && top is Route.StreakDay -> pendingChain = CanvasStore.reminderKey(left.ref)
                leftFresh && top == Route.Gallery -> {
                    finishReturn = true
                    returnChain(left.ref)
                }
                top == Route.Gallery -> {
                    val waiting = pendingChain
                    if (waiting != null) {
                        pendingChain = null
                        finishReturn = true
                        CanvasStore.refOfReminderKey(waiting)?.let { returnChain(it) }
                    } else {
                        // Leaving a canvas (ad-moments F2): canvas_left, then a pop-up ad when the rules allow; one that
                        // shows is this visit's interruption (E10).
                        if (leave != null) {
                            leaveChecking = true
                            val shown = try {
                                app.interstitials.onLeftCanvas(this@MainActivity, leave.first, leave.second, galleryOnTop)
                            } finally {
                                leaveChecking = false
                            }
                            when (shown) {
                                ReturnAd.INTRO -> {
                                    app.interstitials.introShown()
                                    intro = true
                                    leaveAdReturn = true
                                }
                                ReturnAd.INTERSTITIAL -> leaveAdReturn = true
                                ReturnAd.NONE -> Unit
                            }
                        }
                        if (!leaveAdReturn) celebrateLate()
                        // Play Games' turn (T45): a visit that isn't a fresh-finish return, with nothing pushed or shown
                        // over it and no reminder or widget tap about to open something over it (a cold start from one).
                        val clear = stack.top == Route.Gallery && reminderAsk == null && !reviewing && rewarded.ui == null && !adsReminder &&
                            reminderTap == null && !widgetTap && !intro && !leaveAdReturn
                        if (clear) app.onGalleryVisit(finishReturn)
                    }
                }
            }
            // The next leave's pop-up ads load on the gallery, never during play (E6); a no-op under the classic rules.
            if (top == Route.Gallery) app.interstitials.onGallery()
            // The gallery's own videos (a locked picture, fills) load here too, so a tap plays at once (1.1.2: about 1
            // tap in 5 got nothing when the load started on the tap). Never during play; no consent form here.
            if (top == Route.Gallery && app.monetization.adsOn && !app.monetization.entitlements.value.vip) {
                app.ads.start()
                app.ads.preloadRewarded()
            }
        }
        // The shared picture landing (T50): the gallery is in view once its tiles have loaded and consent has settled
        // (the EEA form shows over it), and only then may a share link's picture open over it.
        val galleryLoaded = gallery.state.collectAsStateWithLifecycle().value.loaded
        LaunchedEffect(top == Route.Gallery && galleryLoaded) {
            if (top != Route.Gallery || !galleryLoaded) return@LaunchedEffect
            app.consent.launchSettled.first { it }
            app.sharedLanding.galleryInView()
        }
        // The update check (1.0.10): once a launch, on the gallery after the consent form (never over a canvas).
        LaunchedEffect(top == Route.Gallery && galleryLoaded) {
            if (top != Route.Gallery || !galleryLoaded || app.updateChecked) return@LaunchedEffect
            app.consent.launchSettled.first { it }
            app.updateChecked = true
            updates.onLaunch()
        }
        val landing by app.sharedLanding.ui.collectAsStateWithLifecycle()
        // Done only once its canvas is on the stack: a rotation while it's read runs this again (the stack is saved,
        // so a canvas already pushed isn't pushed twice).
        LaunchedEffect(landing) {
            val open = landing as? LandingUi.Open ?: return@LaunchedEffect
            if (stack.top == Route.Gallery) stack.openTile(open.ref, CanvasEntry.SHARE_LINK, app.store::isFinished)
            app.sharedLanding.opened()
        }
        // A reminder tap (T35): its canvas, or the gallery when it's stale (design system, navigation map). Cleared only
        // once handled: clearing it first changed this effect's key, which cancelled it in `reminderTarget`'s file read
        // whenever a frame came first, and the tap was lost on the gallery.
        val tap = reminderTap
        LaunchedEffect(tap) {
            if (tap == null) return@LaunchedEffect
            app.analytics.log(AnalyticsEvent.reminderOpened(tap.reason))
            val ref = app.reminderTarget(tap.reason, tap.pictureId, tap.canvasKey, tap.day)
            if (stack.top is Route.Canvas) play.close()
            if (ref == null) stack.popToGallery() else stack.openTile(ref, CanvasEntry.REMINDER, app.store::isFinished)
            // A newer tap that came in meanwhile is its own effect's to clear.
            if (reminderTap === tap) reminderTap = null
        }
        // A streak widget tap (#103): the streak screen with the gallery under it, so back goes to the gallery.
        LaunchedEffect(widgetTap) {
            if (!widgetTap) return@LaunchedEffect
            widgetTap = false
            if (stack.top is Route.Canvas) play.close()
            stack.popToGallery()
            stack.openStreak("widget")
        }
        // Ads are preloaded: the extra-canvas or More colors video (#29) starts loading as soon as Preview offers it.
        val previewVideo = top == Route.Preview &&
            PhotoFlowRules.previewPrimary(allowance, flow.choice, flow.moreUnlocked, app.monetization.adsOn) != PreviewPrimary.START
        LaunchedEffect(previewVideo) {
            if (previewVideo) {
                app.ads.start()
                app.ads.preloadRewarded()
            }
        }
        LaunchedEffect(rewarded.event) {
            when (val event = rewarded.event) {
                null -> return@LaunchedEffect
                // A picture that isn't there (yet: a dated drop before its date, T36) leaves the player on the gallery.
                is RewardedEvent.OpenPicture -> app.openableRef(event.id)?.let { stack.openTile(it, isFinished = app.store::isFinished) }
                RewardedEvent.StartPhotoCanvas -> {
                    photoFlow.onMoreColorsUnlocked()
                    photoFlow.start()
                }
                RewardedEvent.MoreColorsUnlocked -> photoFlow.onMoreColorsUnlocked()
                is RewardedEvent.StreakRestored -> streakScreen.restored(event.length, event.days)
            }
            rewarded.onEventHandled()
        }
        val inPhotoFlow = top == Route.Crop || top == Route.Size || top == Route.Preview
        LaunchedEffect(inPhotoFlow) {
            if (inPhotoFlow && !photoFlow.hasDraft) stack.dropPhotoFlow()
        }
        // System back always goes one step up (design D3); on the Gallery it leaves the app. The canvas handles
        // its own back so it can close its session first.
        BackHandler(enabled = top != Route.Gallery && top !is Route.Canvas) {
            if (top is Route.Completion) leaveCompletion(top) else stack.pop()
        }
        LaunchedEffect(top is Route.Completion) { if (top !is Route.Completion) completion.onLeft() }

        // The one-time "Music is playing" chip (T42, D24): on a gallery visit while music plays, once the return's
        // reminder ask, Play's review sheet (T39) or rewarded sheet has closed.
        val musicPlaying by app.music.playing.collectAsStateWithLifecycle()
        var musicChip by remember { mutableStateOf(false) }
        val sheetUp = reminderAsk != null || reviewing || rewarded.ui != null || intro || adsReminder

        // After a pop-up ad that really played (1.0.9, design DR2): decided once, when the gallery is back and the intro
        // sheet is gone. The sheet shows when Interstitials allows it and Play's prices are already here; the intro's
        // reward leads the sheet (DR3), or is the usual gallery line when it doesn't show.
        val adClosed by app.interstitials.adClosed.collectAsStateWithLifecycle()
        LaunchedEffect(adClosed, top == Route.Gallery, intro) {
            if (adClosed == null || top != Route.Gallery || intro) return@LaunchedEffect
            val prices = app.billing.prices.value
            // A payment still pending in this process isn't "ads off" yet, but its player has decided (review).
            val free = !entitlements.adsRemoved && membership != Membership.VIP_UNCONFIRMED && !app.billing.paymentPending()
            // NonCancellable: a recomposition mid-decision must not lose a turn whose day is already marked (review).
            val turn = withContext(NonCancellable) {
                app.interstitials.takeReminder(pricesReady = prices is PricesUi.Ready, free = free)
            } ?: return@LaunchedEffect
            val rewardLine = turn.reward?.result(words)
            if (turn.sheet) {
                app.billing.purchaseHandled()
                adsReminderLead = rewardLine
                adsReminder = true
                val both = (prices as? PricesUi.Ready)?.prices?.removeAds != null
                app.analytics.log(AnalyticsEvent.adsReminderSeen(if (both) "both" else "vip_only"))
            } else if (rewardLine != null) {
                galleryNotice = rewardLine
            }
        }
        // The sheet belongs to that gallery moment: another screen taking the gallery closes it (review), and one
        // restored after a process death goes if ads are off by now.
        LaunchedEffect(adsReminder, top == Route.Gallery, entitlements.adsRemoved) {
            if (!adsReminder) return@LaunchedEffect
            if (top != Route.Gallery || entitlements.adsRemoved) {
                adsReminder = false
                app.analytics.log(AnalyticsEvent.adsReminderClosed(AdsReminderClose.LEFT))
            }
        }
        LaunchedEffect(top == Route.Gallery, musicPlaying, sheetUp) {
            if (top != Route.Gallery) {
                musicChip = false
            } else if (MusicRules.showChip(app.settings.musicChipShown, musicPlaying, onGallery = true, sheetUp = sheetUp)) {
                app.settings.musicChipShown()
                musicChip = true
            }
        }

        when (top) {
            Route.Gallery -> {
                LaunchedEffect(Unit) { if (!flow.decoding) photoFlow.clearDraft() }
                SendAchievementsWhileShown(app.achievements)
                GalleryScreen(
                    vm = gallery,
                    decodeFailed = flow.decodeFailed,
                    allowance = allowance,
                    unlocked = unlocked,
                    entitlements = entitlements,
                    onNewFromPhoto = pickPhoto,
                    onOpen = { tile, entry ->
                        scope.launch {
                            // 1.1.2 (ad-placements.md): a started, unfinished picture opened from its tile may show the
                            // canvas-open ad first, once a session; the canvas opens when the ad is gone.
                            if (tile.started && !tile.done && entry == CanvasEntry.GALLERY) {
                                app.interstitials.beforeStartedCanvas(this@MainActivity, tile.ref, galleryOnTop)
                            }
                            stack.openTile(tile.ref, entry, app.store::isFinished)
                        }
                    },
                    onLocked = { tile -> rewarded.open(RewardTarget.Picture(tile.ref.id), this@MainActivity) },
                    onSettings = { stack.push(Route.Settings) },
                    onStreak = { source -> stack.openStreak(source) },
                    showVip = firstSessionOver,
                    onVip = { openVip(VIP_ACTION_TAG, "gallery") },
                    notice = galleryNotice,
                    // VIP has everything unlimited, so no inventory (#38).
                    inventory = inventory.takeIf { !entitlements.vip },
                    onWatchFills = { rewarded.open(RewardTarget.Fills, this@MainActivity) },
                    onSpin = {
                        app.monetization.spin()?.also {
                            app.analytics.log(AnalyticsEvent.inventoryEarned(it.item, EarnSource.WHEEL, it.amount))
                            if (it.prize == WheelPrize.STREAK_FREEZE) {
                                app.analytics.log(AnalyticsEvent.streakFreezeEarned(if (it.item == Item.STREAK_FREEZE) "freeze" else "fills"))
                            }
                        }
                    },
                    musicChip = musicChip,
                    onMusicChipGone = { musicChip = false },
                    onMusicOff = { app.settings.setMusic(false) },
                    sharedOffer = landing as? LandingUi.Offer,
                    // Opens through the landing's Open, like a picture ready at the first look.
                    onSharedOpen = app.sharedLanding::offerTaken,
                    onSharedOfferGone = app.sharedLanding::offerGone,
                    // Today's gift popup (1.0.7, DR-D8) never takes a fresh finish's return, nor lands over the shell's
                    // own sheets or a reminder or widget tap about to open something.
                    giftPopupBlocked = finishReturn || leaveAdReturn || leaveChecking || sheetUp || reminderTap != null || widgetTap || landing != null,
                    banner = { if (bannerOn) GalleryBanner(app.ads) { app.analytics.log(AnalyticsEvent.bannerShown()) } },
                )
                if (intro) {
                    RewardedIntroSheet(
                        onWatch = {
                            intro = false
                            // The reward is granted in the app's scope, so a recreated Activity can't drop it (review); its
                            // line comes back through Interstitials.adClosed: in the ads sheet, or the gallery (1.0.9, DR3).
                            app.appScope.launch { app.interstitials.playIntro(this@MainActivity, galleryOnTop) }
                        },
                        onSkip = { intro = false },
                    )
                }
                if (adsReminder) {
                    val prices by app.billing.prices.collectAsStateWithLifecycle()
                    val purchase by app.billing.purchase.collectAsStateWithLifecycle()
                    AdsReminderSheet(
                        lead = adsReminderLead,
                        removeAdsPrice = (prices as? PricesUi.Ready)?.prices?.removeAds?.takeIf { !entitlements.removeAds },
                        purchase = purchase,
                        onRemoveAds = {
                            app.billing.purchaseHandled()
                            app.billing.buy(this@MainActivity, Products.REMOVE_ADS, AnalyticsEvent.ADS_REMINDER)
                        },
                        onVip = {
                            adsReminder = false
                            openVip(VIP_ACTION_TAG, AnalyticsEvent.ADS_REMINDER)
                        },
                        onClose = { how ->
                            adsReminder = false
                            app.analytics.log(AnalyticsEvent.adsReminderClosed(how))
                        },
                        onSucceeded = { adsReminder = false },
                        returnFocusTo = VIP_ACTION_TAG,
                    )
                }
            }
            Route.Settings -> {
                SendAchievementsWhileShown(app.achievements)
                SettingsScreen(
                    onBack = { stack.pop() },
                    onMembership = { openVip(MEMBERSHIP_TAG, "membership") },
                    onHowToPlay = { stack.push(Route.HowToPlay) },
                )
            }
            Route.HowToPlay -> HowToPlayScreen(onBack = { stack.pop() })
            Route.Paywall -> {
                val prices by app.billing.prices.collectAsStateWithLifecycle()
                val purchase by app.billing.purchase.collectAsStateWithLifecycle()
                PaywallScreen(
                    prices = prices,
                    purchase = purchase,
                    entitlements = entitlements,
                    onBuy = { product -> app.billing.buy(this@MainActivity, product, paywallSource) },
                    onRetryPrices = app.billing::loadPrices,
                    onClose = {
                        app.billing.purchaseHandled()
                        stack.pop()
                    },
                    returnFocusTo = paywallTrigger,
                )
            }
            Route.Crop -> CropScreen(
                state = flow,
                onRatio = photoFlow::onRatio,
                onView = photoFlow::onCropView,
                onNext = { rect ->
                    photoFlow.onCropNext(rect)
                    stack.push(Route.Size)
                },
                onBack = { stack.pop() },
            )
            Route.Size -> SizeScreen(flow, photoFlow::onSize, onNext = { stack.push(Route.Preview) }, onBack = { stack.pop() })
            Route.Preview -> PreviewScreen(
                state = flow,
                allowance = allowance,
                kept = inventory.canvases,
                onStart = photoFlow::start,
                onWatchVideo = { rewarded.open(RewardTarget.PhotoCanvas, this@MainActivity) },
                onChoice = photoFlow::onChoice,
                onWatchColors = { rewarded.open(RewardTarget.Colors, this@MainActivity) },
                adsOn = app.monetization.adsOn,
                onChooseAnother = {
                    stack.popToGallery()
                    pickPhoto()
                },
                onBack = { stack.pop() },
            )
            is Route.Canvas -> PlayScreen(
                ref = top.ref,
                entry = top.entry,
                adBreak = adBreak,
                onBack = { stack.pop() },
                onLeft = {
                    app.interstitials.canvasLeft(top.ref, it)
                    pendingLeave = top.ref to it
                },
                onFinished = {
                    app.monetization.onPictureFinished()
                    completion.onFinished(top.ref)
                    stack.finished(top.ref)
                },
            )
            is Route.Completion -> CompletionScreen(
                ref = top.ref,
                // Still fresh after a rotation (no "Play again", leaving checks the interstitial).
                fresh = completion.fresh.isFresh(top),
                vm = completion,
                onDone = { leaveCompletion(top) },
                onPlayAgain = { stack.playAgain(top.ref) },
            )
            is Route.StreakDay -> {
                val data = remember(top) { streakDay.take() }
                if (data == null) {
                    // Nothing to show (already shown, or the process died since): straight on to the gallery.
                    LaunchedEffect(top) { stack.popToGallery() }
                } else {
                    StreakCelebration(
                        data,
                        streakDay,
                        onContinue = {
                            streakDay.done()
                            stack.popToGallery()
                        },
                        onSeeStreak = { repair ->
                            streakDay.done()
                            stack.openStreak(if (repair) "celebration_repair" else "celebration")
                        },
                        // The share sheet opens over the celebration; back from it lands here again (#104).
                        onShare = { card, milestone -> startActivity(ShareIntents.streakChooser(this, card, milestone)) },
                    )
                }
            }
            is Route.Streak -> {
                // Logged once per opening, not again after a rotation.
                var logged by rememberSaveable(top) { mutableStateOf(false) }
                LaunchedEffect(top) {
                    streakScreen.opened(top.source, log = !logged)
                    logged = true
                }
                val galleryState by gallery.state.collectAsStateWithLifecycle()
                // Today's picture (the screen's quiet button) opens like the Today card, while it's there to finish.
                val todayTile = galleryState.today?.tile?.takeIf { !it.done }
                val offered = streakScreen.ui.collectAsStateWithLifecycle().value.repair != null
                // The repair's video (#102) loads ahead while an offer stands, as Preview's does; leaving the screen
                // drops the panel's video state (never while it's showing). A rotation keeps it, as the sheet does.
                LaunchedEffect(offered) {
                    if (offered && !entitlements.vip) {
                        app.ads.start()
                        app.ads.preloadRewarded()
                    }
                }
                DisposableEffect(Unit) {
                    onDispose {
                        if (!this@MainActivity.isChangingConfigurations && rewarded.ui?.target == RewardTarget.StreakRepair) rewarded.dismiss()
                    }
                }
                StreakScreen(
                    streakScreen,
                    onBack = { stack.pop() },
                    onToday = todayTile?.let { tile ->
                        {
                            if (tile.locked(unlocked, entitlements, app.monetization.adsOn, galleryState.todayFree)) {
                                rewarded.open(RewardTarget.Picture(tile.ref.id), this@MainActivity)
                            } else {
                                scope.launch { stack.openTile(tile.ref, CanvasEntry.TODAY_CARD, app.store::isFinished) }
                            }
                        }
                    },
                    video = rewarded.ui?.takeIf { it.target == RewardTarget.StreakRepair },
                    repair = RepairActions(
                        onWatch = { rewarded.repairStreak(this@MainActivity) },
                        onGrace = rewarded::useGrace,
                        onVipRepair = streakScreen::vipRepair,
                    ),
                )
            }
        }

        val ask = reminderAsk
        if (ask != null && top == Route.Gallery) {
            ReminderAskSheet(
                time = Reminders.timeLabel(this@MainActivity, reminderMinutes),
                onYes = {
                    reminderAsk = null
                    when {
                        NotificationPermission.needed(this@MainActivity) -> {
                            app.reminders.permissionRequested()
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        app.reminders.notificationsAllowed() -> app.reminders.askAnswered(AskResult.GRANTED)
                        // Gemmory's notifications or the channel are off (Android 10-12, or switched off): on, and the
                        // system page opens, as the Settings switch does (founder, 2026-10-20).
                        else -> {
                            app.reminders.askAnswered(AskResult.BLOCKED)
                            NotificationPermission.openSettings(this@MainActivity)
                        }
                    }
                },
                onNotNow = {
                    reminderAsk = null
                    app.reminders.askAnswered(AskResult.DECLINED_IN_APP)
                },
            )
        }

        // The streak repair's video is drawn inline on the streak screen (#102), never as the sheet.
        rewarded.ui?.takeIf { it.target != RewardTarget.StreakRepair }?.let { ui ->
            RewardedSheet(
                ui = ui,
                onWatch = { rewarded.watch(this@MainActivity) },
                onGrace = rewarded::useGrace,
                onTryAgain = { rewarded.tryAgain(this@MainActivity) },
                // "Or get VIP…" / "Get VIP…": the sheet closes and the paywall opens over the same screen.
                onVip = {
                    rewarded.dismiss()
                    openVip(
                        when (val target = ui.target) {
                            is RewardTarget.Picture -> tileTag(app.pictureRef(target.id))
                            RewardTarget.PhotoCanvas, RewardTarget.Colors -> "preview-primary"
                            RewardTarget.Fills -> INVENTORY_TAG
                            RewardTarget.StreakRepair -> STREAK_REPAIR_TAG
                        },
                        when (ui.target) {
                            is RewardTarget.Picture -> "rewarded_picture"
                            RewardTarget.PhotoCanvas -> "rewarded_photo"
                            RewardTarget.Colors -> "rewarded_colors"
                            RewardTarget.Fills -> "rewarded_fills"
                            RewardTarget.StreakRepair -> "streak_repair"
                        },
                    )
                },
                onDismiss = rewarded::dismiss,
                // TalkBack focus goes back to the locked tile or Preview's "Watch a video" (design D19).
                returnFocusTo = when (val target = ui.target) {
                    is RewardTarget.Picture -> tileTag(app.pictureRef(target.id))
                    RewardTarget.PhotoCanvas, RewardTarget.Colors -> "preview-primary"
                    RewardTarget.Fills -> INVENTORY_TAG
                    RewardTarget.StreakRepair -> STREAK_REPAIR_TAG
                },
                // Unlock tokens (#38) on a locked picture's sheet.
                tokens = inventory.tokens,
                onToken = rewarded::useToken,
            )
        }
    }
}

/** How long Done waits for the finish's streak day to resolve (#101) before leaving without a celebration. */
private const val SETTLE_MS = 1_000L

/** A celebration missed by a cold start still shows in full this soon after the finish (G9). */
private const val LATE_CELEBRATION_MS = 30 * 60 * 1_000L

/** How long the gallery waits for the ad SDK before giving up on the banner for that visit (1.1.2). */
private const val BANNER_WAIT_MS = 30_000L
