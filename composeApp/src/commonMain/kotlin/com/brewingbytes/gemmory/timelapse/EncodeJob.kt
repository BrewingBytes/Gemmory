package com.brewingbytes.gemmory.timelapse

import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef

/**
 * What one time-lapse is made from, as [EncodeManager] sees it (common since iOS Stage 2, T65): the canvas's grid, its
 * placement log in order and the band title. [watermark]: for everyone but VIP (tier table), the Gemmory row on every
 * frame and the end card (T53); a founder clip ([ShareFrame.CLIP], #144) has its own lockup. A log shorter than the
 * grid is a progress share (#36): it ends on the canvas as it stands.
 *
 * Each platform's request adds where its backend reads the cropped source photo from (design D26's 1 s intro) and
 * makes its own [feed] and [withWatermark] copies ([R]).
 */
abstract class EncodeJob<R : EncodeJob<R>>(
    val ref: CanvasRef,
    val pattern: Pattern,
    val log: IntArray,
    val title: String,
    val watermark: Boolean,
    val frame: ShareFrame,
) {
    val medium: ShareLink.Medium
        get() = if (ref.kind == CanvasKind.PHOTO) ShareLink.Medium.PHOTO else ShareLink.Medium.BUNDLED

    /** The picture's id for the share link (T50): a bundled or remote picture's; never a photo canvas's. */
    val pictureId: String?
        get() = ref.id.takeIf { ref.kind != CanvasKind.PHOTO }

    /** Shared before the last gem (#36). */
    val inProgress: Boolean get() = log.size < pattern.cells.size

    /** A non-VIP player share ends on the Gemmory end card (T53): 504 frames instead of 450. */
    val endCard: Boolean get() = frame == ShareFrame.PLAYER && watermark

    /**
     * A finished non-VIP player share also makes the feed cut (T51) for TikTok, Instagram and YouTube. VIP keeps one
     * clean video, and a progress share has no finished picture to open on.
     */
    val feedCut: Boolean get() = frame == ShareFrame.PLAYER && watermark && !inProgress

    /** The band's "47% done" line for a progress share; null for a finished picture. */
    val progressLine: ProgressLine? get() = if (inProgress) ProgressShare.line(log.size, pattern.cells.size) else null

    /**
     * The MP4 cache key (eng D2): canvas id + log length + watermark flag + frame version. A progress video's key says
     * so (#36), so it's never taken for the finished one, and every new gem makes a new one. The version keeps a video
     * cached before T53 from being shared in the old frame. The feed cut (T51) has its own, versioned apart.
     */
    val key: String
        get() = if (frame == ShareFrame.FEED) {
            "${ref.id}.${log.size}.$FEED.$FEED_VERSION"
        } else {
            "${ref.id}.${if (inProgress) "$PROGRESS." else ""}${log.size}.${if (watermark) "wm" else "clean"}.$FRAME_VERSION"
        }

    /** The feed cut of this share (T51). */
    abstract fun feed(): R

    /** The same video with or without the watermark: decided at Share time, so a player who just became VIP gets none. */
    abstract fun withWatermark(watermark: Boolean): R

    companion object {
        /** Marks a progress share's files in the cache's `timelapse/` folder. */
        const val PROGRESS = "progress"

        /** Bumped when the player's frame changes, so cached MP4s in an older frame aren't reused (T53: v2). */
        const val FRAME_VERSION = "v2"

        /** Marks the feed cut's files (T51). */
        const val FEED = "feed"

        /** Bumped when the feed cut's frame changes. */
        const val FEED_VERSION = "v1"
    }
}
