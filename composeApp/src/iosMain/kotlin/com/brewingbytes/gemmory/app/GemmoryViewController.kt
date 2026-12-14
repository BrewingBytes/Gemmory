package com.brewingbytes.gemmory.app

import androidx.compose.ui.window.ComposeUIViewController
import com.brewingbytes.gemmory.ads.ConsentForms
import com.brewingbytes.gemmory.audio.IosAudioSession
import com.brewingbytes.gemmory.audio.IosMusic
import com.brewingbytes.gemmory.converter.Lab
import com.brewingbytes.gemmory.converter.PaletteColor
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.photo.FixturePhotoPicker
import com.brewingbytes.gemmory.photo.IosPhotoPicker
import com.brewingbytes.gemmory.save.GridCodec
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.storage.PhotoCipher
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.telemetry.AnalyticsSink
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIViewController
import platform.darwin.NSObjectProtocol

/**
 * The app's entry point on iOS (Stage 2, T65): the Swift shell shows this view controller. The services and the graph
 * are built once per process, as Android's `GemmoryApp` builds them (eng D6), with the Swift shell's [cipher] for the
 * photo canvases (eng D11) and its [background] for the time-lapse encodes (design D4). [reset] deletes every canvas first and puts the music back as on a fresh install (on, not yet started, chip not shown), so a UI test starts from a fresh install's gallery;
 * [photoFixture] puts a drawn photo where PHPicker would be (UI tests only, [FixturePhotoPicker]).
 *
 * Firebase (eng D15): [crashlytics] is true and [analytics] set only in builds that send, after the shell has started
 * Firebase; [consentForms] is UMP, asked at once (the first launch's form before anything else, design D3).
 * [skipConsent] marks the first launch's form as answered (UI tests only, as Android's tests seed it).
 *
 * The launch funnel (T46) starts at the app's first foreground, not here: iOS may make the scene before the app is
 * active. [firstRun] counts this launch as a fresh install's first and adds a one-color 8×6 photo canvas a UI test can
 * finish in 48 taps, to reach T56's question (UI tests only, as Android's `resetFirstRunForTest`).
 */
fun GemmoryViewController(
    cipher: PhotoCipher,
    background: BackgroundEncodes,
    consentForms: ConsentForms,
    crashlytics: Boolean,
    analytics: AnalyticsSink?,
    reset: Boolean,
    photoFixture: Boolean,
    skipConsent: Boolean,
    firstRun: Boolean,
): UIViewController {
    // `.ambient` before the first sound (design system → iOS → Audio).
    IosAudioSession.activate()
    val services = IosServices(cipher, background, consentForms, crashlytics, analytics, forceFirstRun = firstRun)
    if (skipConsent) services.consent.skipFormForTest()
    services.consent.onLaunch()
    if (reset) services.files.deleteRecursive(StorageLayout.CANVASES)
    services.sweepAtLaunch()
    // Written here, before the gallery's first list, and anew each launch, so a test always finds it unfinished.
    if (firstRun) services.store.repository.run {
        delete(FIRST_RUN_CANVAS)
        create(FIRST_RUN_CANVAS, GridCodec.encode(onePlainColor()))
    }
    whenFirstActive(services::onFirstForeground)
    val graph = AppGraph(services)
    if (reset) graph.settings.resetMusicForTest()
    var host: UIViewController? = null
    val picker = if (photoFixture) FixturePhotoPicker() else IosPhotoPicker { host }
    val shell = IosShellUi(IosShareSheet(services.cachesDir, services.analytics) { host }, background, services.reporter)
    val music = IosMusic(graph.settings, services.reporter, services.encodes.manager.encoding, services.appScope)
    return ComposeUIViewController { IosApp(services, graph, picker, shell, music) }.also { host = it }
}

/** Runs [block] once, when the app is first active: now, or at the first `UIApplicationDidBecomeActiveNotification`. */
private fun whenFirstActive(block: () -> Unit) {
    if (UIApplication.sharedApplication.applicationState == UIApplicationState.UIApplicationStateActive) return block()
    val center = NSNotificationCenter.defaultCenter
    var token: NSObjectProtocol? = null
    token = center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, NSOperationQueue.mainQueue) { _ ->
        token?.let(center::removeObserver)
        token = null
        block()
    }
}

/** `-first-run`'s photo canvas: every cell the one red, so any tap on it places a gem. */
internal val FIRST_RUN_CANVAS = CanvasRef(CanvasKind.PHOTO, "first-run-red")

private fun onePlainColor() = Pattern(8, 6, listOf(PaletteColor(1, 0xFFE53935.toInt(), Lab(53.0, 80.0, 67.0))), IntArray(48))
