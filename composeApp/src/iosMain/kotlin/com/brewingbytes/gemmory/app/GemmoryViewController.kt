package com.brewingbytes.gemmory.app

import androidx.compose.ui.window.ComposeUIViewController
import com.brewingbytes.gemmory.ads.ConsentForms
import com.brewingbytes.gemmory.audio.IosAudioSession
import com.brewingbytes.gemmory.audio.IosMusic
import com.brewingbytes.gemmory.photo.FixturePhotoPicker
import com.brewingbytes.gemmory.photo.IosPhotoPicker
import com.brewingbytes.gemmory.storage.PhotoCipher
import com.brewingbytes.gemmory.storage.StorageLayout
import com.brewingbytes.gemmory.telemetry.AnalyticsSink
import platform.UIKit.UIViewController

/**
 * The app's entry point on iOS (Stage 2, T65): the Swift shell shows this view controller. The services and the graph
 * are built once per process, as Android's `GemmoryApp` builds them (eng D6), with the Swift shell's [cipher] for the
 * photo canvases (eng D11) and its [background] for the time-lapse encodes (design D4). [reset] deletes every canvas first and puts the music back as on a fresh install (on, not yet started, chip not shown), so a UI test starts from a fresh install's gallery;
 * [photoFixture] puts a drawn photo where PHPicker would be (UI tests only, [FixturePhotoPicker]).
 *
 * Firebase (eng D15): [crashlytics] is true and [analytics] set only in builds that send, after the shell has started
 * Firebase; [consentForms] is UMP, asked at once (the first launch's form before anything else, design D3).
 * [skipConsent] marks the first launch's form as answered (UI tests only, as Android's tests seed it).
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
): UIViewController {
    // `.ambient` before the first sound (design system → iOS → Audio).
    IosAudioSession.activate()
    val services = IosServices(cipher, background, consentForms, crashlytics, analytics)
    if (skipConsent) services.consent.skipFormForTest()
    services.consent.onLaunch()
    if (reset) services.files.deleteRecursive(StorageLayout.CANVASES)
    services.sweepAtLaunch()
    val graph = AppGraph(services)
    if (reset) graph.settings.resetMusicForTest()
    var host: UIViewController? = null
    val picker = if (photoFixture) FixturePhotoPicker() else IosPhotoPicker { host }
    val shell = IosShellUi(IosShareSheet(services.cachesDir, services.analytics) { host }, background, services.reporter)
    val music = IosMusic(graph.settings, services.reporter, services.encodes.manager.encoding, services.appScope)
    return ComposeUIViewController { IosApp(services, graph, picker, shell, music) }.also { host = it }
}
