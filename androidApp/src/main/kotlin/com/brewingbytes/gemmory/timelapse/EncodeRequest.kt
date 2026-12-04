package com.brewingbytes.gemmory.timelapse

import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.storage.CanvasRef
import java.io.File

/**
 * One time-lapse on Android: the shared [EncodeJob] (grid, log, title, watermark, frame, cache key) plus the cropped
 * source photo of a photo canvas as a file, for the 1 s intro (design D26).
 */
class EncodeRequest(
    ref: CanvasRef,
    pattern: Pattern,
    log: IntArray,
    title: String,
    val source: File?,
    watermark: Boolean,
    frame: ShareFrame = ShareFrame.PLAYER,
) : EncodeJob<EncodeRequest>(ref, pattern, log, title, watermark, frame) {
    override fun feed() = EncodeRequest(ref, pattern, log, title, source, watermark, ShareFrame.FEED)

    override fun withWatermark(watermark: Boolean) = EncodeRequest(ref, pattern, log, title, source, watermark, frame)

    companion object {
        const val PROGRESS = EncodeJob.PROGRESS
        const val FRAME_VERSION = EncodeJob.FRAME_VERSION
        const val FEED = EncodeJob.FEED
        const val FEED_VERSION = EncodeJob.FEED_VERSION
    }
}
