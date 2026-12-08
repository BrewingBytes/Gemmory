package com.brewingbytes.gemmory.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.brewingbytes.gemmory.audio.IosMusic
import com.brewingbytes.gemmory.completion.CompletionScreen
import com.brewingbytes.gemmory.game.MusicRules
import com.brewingbytes.gemmory.completion.CompletionViewModel
import com.brewingbytes.gemmory.completion.isFresh
import com.brewingbytes.gemmory.completion.left
import com.brewingbytes.gemmory.gallery.GalleryScreen
import com.brewingbytes.gemmory.gallery.GalleryViewModel
import com.brewingbytes.gemmory.nav.BackStack
import com.brewingbytes.gemmory.nav.EdgeSwipe
import com.brewingbytes.gemmory.nav.Route
import com.brewingbytes.gemmory.photo.CropScreen
import com.brewingbytes.gemmory.photo.GettingPhotoScreen
import com.brewingbytes.gemmory.photo.PhotoPicking
import com.brewingbytes.gemmory.photo.PhotoFlowViewModel
import com.brewingbytes.gemmory.photo.PhotoNav
import com.brewingbytes.gemmory.photo.PreviewScreen
import com.brewingbytes.gemmory.photo.SizeScreen
import com.brewingbytes.gemmory.play.PlayScreen
import com.brewingbytes.gemmory.settings.HowToPlayScreen
import com.brewingbytes.gemmory.settings.SettingsScreen
import com.brewingbytes.gemmory.settings.LinkRow
import com.brewingbytes.gemmory.settings.PRIVACY_CHOICES_TAG
import com.brewingbytes.gemmory.settings.SettingsSlots
import com.brewingbytes.gemmory.ui.GemmoryTheme
import com.brewingbytes.gemmory.ui.rememberReducedMotion
import kotlinx.coroutines.launch
import platform.Foundation.NSBundle

/**
 * The iOS app (iOS Stage 2, T65): the shared screens of the core loop on the shared [BackStack], routed as Android's
 * `MainActivity` routes them. What iOS adds is the design D2 back table ([EdgeSwipe]: the left-edge swipe per screen)
 * and the 300 ms push (design system → iOS → Back). Routes of later stages (Paywall, streak) go back to the gallery.
 */
@Composable
fun IosApp(services: IosServices, graph: AppGraph, picker: PhotoPicking, shell: IosShellUi, music: IosMusic) {
    CompositionLocalProvider(LocalAppGraph provides graph, LocalShellUi provides shell) {
        GemmoryTheme(graph.words) {
            val stack = rememberSaveable(saver = BackStack.saver) { BackStack() }
            Routes(stack, services, picker, music)
        }
    }
}

/** One screen of the stack, with how deep it sits, so a push slides in and a pop slides out. */
private data class Shown(val route: Route, val depth: Int)

@Composable
private fun Routes(stack: BackStack, services: IosServices, picker: PhotoPicking, music: IosMusic) {
    val photoFlow = graphViewModel { PhotoFlowViewModel(this, it) }
    val gallery = graphViewModel { GalleryViewModel(this, it) }
    val completion = graphViewModel { CompletionViewModel(this, it) }
    val flow by photoFlow.state.collectAsStateWithLifecycle()
    val allowance by services.access.allowance.collectAsStateWithLifecycle()
    val unlocked by services.access.unlocked.collectAsStateWithLifecycle()
    val entitlements by services.access.entitlements.collectAsStateWithLifecycle()
    val inventory by services.access.inventory.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val version = remember { NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "" }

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

    val top = stack.top
    // No streak celebration before Stage 4: Done (or back) on a completion goes to the gallery.
    val leaveCompletion: (Route.Completion) -> Unit = { stack.popToGallery() }
    var previous by remember { mutableStateOf<Route?>(null) }
    LaunchedEffect(top) {
        val left = previous
        previous = top
        // As Android's MainActivity: a completion left is a still from now on, and T56's row stays with it.
        if (left is Route.Completion && left != top) completion.fresh.left(left)
        if (left is Route.Completion && (top as? Route.Completion)?.ref != left.ref) completion.leftCompletion(left.ref)
    }
    val inPhotoFlow = top == Route.Crop || top == Route.Size || top == Route.Preview
    LaunchedEffect(inPhotoFlow) {
        if (inPhotoFlow && !photoFlow.hasDraft) stack.dropPhotoFlow()
    }
    LaunchedEffect(top is Route.Completion) { if (top !is Route.Completion) completion.onLeft() }
    LaunchedEffect(top is Route.Canvas) {
        // Remote pictures (#43): nothing downloads during play. A running check stops; the next Gallery visit retries.
        if (top is Route.Canvas) services.remotePictures.pause()
        if (top is Route.Canvas) music.canvasOpened()
    }

    // The one-time "Music is playing" chip (T42, D24), as on Android. No reminder ask, review or rewarded sheet
    // comes back to the gallery on iOS yet, so nothing makes it wait.
    val settings = LocalAppGraph.current.settings
    val musicPlaying by music.playing.collectAsStateWithLifecycle()
    var musicChip by remember { mutableStateOf(false) }
    LaunchedEffect(top == Route.Gallery, musicPlaying) {
        if (top != Route.Gallery) {
            musicChip = false
        } else if (MusicRules.showChip(settings.musicChipShown, musicPlaying, onGallery = true, sheetUp = false)) {
            settings.musicChipShown()
            musicChip = true
        }
    }

    val freshCompletion = top is Route.Completion && completion.fresh.isFresh(top)
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = EdgeSwipe.on(top, freshCompletion),
        onBackCompleted = { if (top is Route.Completion) leaveCompletion(top) else stack.pop() },
    )

    val reducedMotion = rememberReducedMotion()
    AnimatedContent(
        targetState = Shown(top, stack.routes.size),
        transitionSpec = { push(initialState, targetState, reducedMotion) },
        contentKey = { it.route },
        label = "routes",
    ) { shown ->
        when (val route = shown.route) {
            Route.Gallery -> {
                // Outside the swap below: the gallery coming back as Crop opens must not clear the new draft.
                LaunchedEffect(Unit) { if (!flow.gettingPhoto) photoFlow.clearDraft() }
                // Design D6: from the picker closing until Crop, in place of the gallery (so VoiceOver and taps
                // can't reach the gallery under it).
                if (flow.gettingPhoto) {
                    GettingPhotoScreen(
                        onCancel = {
                            picker.cancel()
                            photoFlow.cancelPhoto()
                        },
                    )
                    return@AnimatedContent
                }
                GalleryScreen(
                    vm = gallery,
                    decodeFailed = flow.decodeFailed,
                    allowance = allowance,
                    unlocked = unlocked,
                    entitlements = entitlements,
                    onNewFromPhoto = {
                        photoFlow.onDecodeMessageShown()
                        picker.pick(photoFlow::onPhotoFetching, photoFlow::onPhotoPicked, photoFlow::onPhotoUnavailable)
                    },
                    onOpen = { tile, entry -> scope.launch { stack.openTile(tile.ref, entry, services.store::isFinished) } },
                    // Nothing is locked while there are no ads (AdsOffAccess).
                    onLocked = { tile -> scope.launch { stack.openTile(tile.ref, isFinished = services.store::isFinished) } },
                    onSettings = { stack.push(Route.Settings) },
                    inventory = inventory,
                    onWatchFills = { scope.launch { services.adsOff.earnFills() } },
                    giftPopupBlocked = true,
                    musicChip = musicChip,
                    onMusicChipGone = { musicChip = false },
                    onMusicOff = { settings.setMusic(false) },
                )
            }
            Route.Settings -> SettingsScreen(
                onBack = { stack.pop() },
                version = version,
                slots = SettingsSlots(
                    // Privacy choices (design D3), only when UMP says privacy options are required, as on Android.
                    account = {
                        val privacyChoices by services.consent.privacyOptionsRequired.collectAsStateWithLifecycle()
                        if (privacyChoices) {
                            LinkRow(services.words().text("settings_privacy_choices"), PRIVACY_CHOICES_TAG, services.consent::showPrivacyOptions)
                        }
                    },
                    howToPlay = { stack.push(Route.HowToPlay) },
                ),
            )
            Route.HowToPlay -> HowToPlayScreen(onBack = { stack.pop() })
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
                // "Start canvas" past today's free one: the canvas a video would give, free (Android's ads-off, #203).
                onWatchVideo = {
                    scope.launch {
                        services.adsOff.grantCanvas()
                        photoFlow.onMoreColorsUnlocked()
                        photoFlow.start()
                    }
                },
                onChoice = photoFlow::onChoice,
                onWatchColors = photoFlow::onMoreColorsUnlocked,
                adsOn = services.access.adsOn,
                onChooseAnother = { stack.popToGallery() },
                onBack = { stack.pop() },
            )
            is Route.Canvas -> PlayScreen(
                ref = route.ref,
                entry = route.entry,
                onBack = { stack.pop() },
                onFinished = {
                    completion.onFinished(route.ref)
                    stack.finished(route.ref)
                },
                platformBack = false,
            )
            is Route.Completion -> CompletionScreen(
                ref = route.ref,
                fresh = completion.fresh.isFresh(route),
                vm = completion,
                onDone = { leaveCompletion(route) },
                onPlayAgain = { stack.playAgain(route.ref) },
            )
            // Paywall comes in Stage 3, the streak screens in Stage 4: nothing pushes them yet.
            Route.Paywall, is Route.StreakDay, is Route.Streak -> LaunchedEffect(Unit) { stack.popToGallery() }
        }
    }
}

/**
 * A push slides the new screen in from the right over 300 ms while the one below moves a third of the way left, as
 * UIKit's own push does; a pop plays it backwards. A swap in place, or reduced motion, is instant.
 */
private fun push(from: Shown, to: Shown, reducedMotion: Boolean): ContentTransform {
    val spec = tween<IntOffset>(PUSH_MS)
    return when {
        reducedMotion || to.depth == from.depth -> EnterTransition.None togetherWith ExitTransition.None
        to.depth > from.depth -> slideInHorizontally(spec) { it } togetherWith slideOutHorizontally(spec) { -it / 3 }
        else -> slideInHorizontally(spec) { -it / 3 } togetherWith slideOutHorizontally(spec) { it }
    }.apply { targetContentZIndex = if (to.depth >= from.depth) 1f else -1f }
}

private const val PUSH_MS = 300
