package com.brewingbytes.gemmory.audio

import com.brewingbytes.gemmory.game.MusicTrack

/** The music both platforms play (T42; tools/sounds/PROVENANCE.md), under composeApp's `files/`. */
object MusicFiles {
    /**
     * The six loops in their order, each played once except the 34s Heavenly Loop, three times in a row so it isn't
     * heard too often.
     */
    val TRACKS: List<Pair<String, MusicTrack>> = listOf(
        "music/music_1.m4a" to MusicTrack(plays = 3),
        "music/music_2.m4a" to MusicTrack(),
        "music/music_3.m4a" to MusicTrack(),
        "music/music_4.m4a" to MusicTrack(),
        "music/music_5.m4a" to MusicTrack(),
        "music/music_6.m4a" to MusicTrack(),
    )
}
