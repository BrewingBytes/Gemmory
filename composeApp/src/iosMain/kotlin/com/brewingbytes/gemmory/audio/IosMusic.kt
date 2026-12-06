package com.brewingbytes.gemmory.audio

import com.brewingbytes.gemmory.compose.res.Res
import com.brewingbytes.gemmory.game.FocusChange
import com.brewingbytes.gemmory.game.Music
import com.brewingbytes.gemmory.game.MusicGates
import com.brewingbytes.gemmory.game.MusicOutput
import com.brewingbytes.gemmory.settings.AppSettings
import com.brewingbytes.gemmory.telemetry.NonFatalReporter
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionSilenceSecondaryAudioHintNotification
import platform.AVFAudio.AVAudioSessionSilenceSecondaryAudioHintTypeBegin
import platform.AVFAudio.AVAudioSessionSilenceSecondaryAudioHintTypeKey
import platform.AVFAudio.secondaryAudioShouldBeSilencedHint
import platform.AVFAudio.setActive
import platform.Foundation.NSError
import platform.Foundation.NSFileManager
import platform.Foundation.NSNotification
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.darwin.NSObject
import kotlin.random.Random

/**
 * The app's audio session (design system → iOS → Audio, F12): `.ambient`, so the Silent switch mutes Gemmory and other
 * apps' audio mixes with it. Set before the first sound and made active again on every foreground.
 */
@OptIn(ExperimentalForeignApi::class)
object IosAudioSession {
    fun activate() {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryAmbient, error = null)
        session.setActive(true, error = null)
    }
}

/**
 * Ambient music on iOS (T65; design system, Settings → Music and → iOS → Audio): the shared [Music] fed as Android's
 * `MusicController` feeds it, by the Settings switch and volume, the first canvas (D24), the foreground and time-lapse
 * exports. Two forced differences (F12): iOS can't read the Silent switch, so the ringer gate is always open and music
 * "plays" muted under it; and there are no full-screen ads before Stage 3. Main thread only.
 */
class IosMusic(
    private val settings: AppSettings,
    private val reporter: NonFatalReporter,
    exporting: Flow<Boolean>,
    scope: CoroutineScope,
) {
    private val foreground = MutableStateFlow(UIApplication.sharedApplication.applicationState != UIApplicationState.UIApplicationStateBackground)
    private val _playing = MutableStateFlow(false)

    /** Music is playing now: the gallery's one-time chip waits for it. */
    val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val output = AvMusicOutput(
        MusicFiles.TRACKS.map { it.first },
        onEnded = {
            music.onTrackEnded()
            publish()
        },
        onError = {
            music.onError(it)
            publish()
        },
        onFocus = {
            music.onFocus(it)
            publish()
        },
    )
    private val music: Music = Music(output, MusicFiles.TRACKS.map { it.second }, Random.Default) { reporter.report(it) }

    init {
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(UIApplicationWillEnterForegroundNotification, null, NSOperationQueue.mainQueue) { _ ->
            IosAudioSession.activate()
            foreground.value = true
        }
        center.addObserverForName(UIApplicationDidEnterBackgroundNotification, null, NSOperationQueue.mainQueue) { _ ->
            foreground.value = false
        }
        scope.launch {
            combine(settings.music, settings.musicUnlocked, foreground, exporting) { on, unlocked, front, export ->
                MusicGates(on = on, unlocked = unlocked, foreground = front, exporting = export)
            }.collect {
                music.update(it)
                publish()
            }
        }
        scope.launch { settings.musicVolume.collect(music::setVolume) }
    }

    /** A canvas opened (D24): from now on music plays, in the gallery too. */
    fun canvasOpened() = settings.unlockMusic()

    private fun publish() {
        _playing.value = music.playing
    }
}

/** A music track that couldn't be opened or failed while playing (T42). Codes only, no paths. */
class MusicException(message: String) : Exception(message)

/**
 * [MusicOutput] on `AVAudioPlayer` (T65), one player at a time, on the main thread. Each start and resume fades in over
 * a second, as on Android. iOS has no audio focus to ask for; its nearest events stand in (design system → iOS → Audio):
 * an interruption (a call, Siri) is a transient loss and its end a gain, or a permanent loss when iOS says not to
 * resume; another app's audio starting over ours (the secondary-audio hint) is a permanent loss, which waits for the next
 * foreground as Android's does. A fresh start doesn't go over other audio (`secondaryAudioShouldBeSilencedHint`).
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalResourceApi::class)
internal class AvMusicOutput(
    /** Each track's path under composeApp's `files/` ([MusicFiles.TRACKS]). */
    private val tracks: List<String>,
    private val onEnded: () -> Unit,
    private val onError: (Throwable) -> Unit,
    private val onFocus: (FocusChange) -> Unit,
) : MusicOutput {
    private var player: AVAudioPlayer? = null
    private var track = -1

    /** AVAudioPlayer holds its delegate weakly, so it lives here. */
    private val delegate = object : NSObject(), AVAudioPlayerDelegateProtocol {
        override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
            if (player != this@AvMusicOutput.player) return
            if (successfully) onEnded() else onError(MusicException("music track=$track ended unsuccessfully"))
        }

        override fun audioPlayerDecodeErrorDidOccur(player: AVAudioPlayer, error: NSError?) {
            if (player == this@AvMusicOutput.player) onError(MusicException("music track=$track decode ${error?.domain} ${error?.code}"))
        }
    }

    init {
        val center = NSNotificationCenter.defaultCenter
        center.addObserverForName(AVAudioSessionInterruptionNotification, null, NSOperationQueue.mainQueue) { note ->
            onFocus(interruption(note))
        }
        center.addObserverForName(AVAudioSessionSilenceSecondaryAudioHintNotification, null, NSOperationQueue.mainQueue) { note ->
            if (number(note, AVAudioSessionSilenceSecondaryAudioHintTypeKey) == AVAudioSessionSilenceSecondaryAudioHintTypeBegin) onFocus(FocusChange.LOSS)
        }
    }

    override fun start(track: Int, volume: Float) {
        stop()
        val p = open(track)
        if (!p.prepareToPlay()) throw MusicException("music track=$track failed to open")
        p.delegate = delegate
        this.track = track
        player = p
        p.volume = 0f
        p.play()
        p.setVolume(volume, fadeDuration = FADE_S)
    }

    /** [track]'s player, not yet prepared. AVAudioPlayer's initializer fails with nil, so a missing file is checked first. */
    fun open(track: Int): AVAudioPlayer {
        val url = NSURL.URLWithString(Res.getUri("files/${tracks[track]}"))
        if (url?.path?.let(NSFileManager.defaultManager::fileExistsAtPath) != true) throw MusicException("music track=$track missing")
        return AVAudioPlayer(contentsOfURL = url, error = null)
    }

    override fun pause() {
        player?.pause()
    }

    override fun resume(volume: Float) {
        val p = player ?: return
        p.volume = 0f
        p.play()
        p.setVolume(volume, fadeDuration = FADE_S)
    }

    override fun setVolume(volume: Float) {
        player?.volume = volume
    }

    override fun stop() {
        player?.let {
            it.delegate = null
            it.stop()
        }
        player = null
    }

    override fun otherAudioPlaying(): Boolean = AVAudioSession.sharedInstance().secondaryAudioShouldBeSilencedHint

    /** No focus on iOS: an `.ambient` session always may play. */
    override fun requestFocus(): Boolean = true

    override fun abandonFocus() = Unit

    private fun interruption(note: NSNotification?): FocusChange = when {
        number(note, AVAudioSessionInterruptionTypeKey) == AVAudioSessionInterruptionTypeBegan -> FocusChange.LOSS_TRANSIENT
        (number(note, AVAudioSessionInterruptionOptionKey) ?: 0uL) and AVAudioSessionInterruptionOptionShouldResume != 0uL -> {
            IosAudioSession.activate()
            FocusChange.GAIN
        }
        else -> FocusChange.LOSS
    }

    private fun number(note: NSNotification?, key: String?): ULong? = (note?.userInfo?.get(key) as? NSNumber)?.unsignedLongValue

    private companion object {
        const val FADE_S = 1.0
    }
}
