package com.brewingbytes.gemmory.timelapse

import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.render.FrameRequest
import com.brewingbytes.gemmory.storage.CanvasRef

/**
 * One time-lapse on iOS (Stage 2, T65): the shared [EncodeJob] plus the cropped source photo of a photo canvas as bytes
 * read through the sealed `FileStore` when the encode needs them (eng OV-3: readers pass bytes, never paths), for the
 * 1 s intro (design D26). Null [source]: no photo (a bundled or remote picture).
 */
class IosEncodeRequest(
    ref: CanvasRef,
    pattern: Pattern,
    log: IntArray,
    title: String,
    watermark: Boolean,
    frame: ShareFrame = ShareFrame.PLAYER,
    val source: (() -> ByteArray?)? = null,
) : EncodeJob<IosEncodeRequest>(ref, pattern, log, title, watermark, frame) {
    override fun feed() = IosEncodeRequest(ref, pattern, log, title, watermark, ShareFrame.FEED, source)

    override fun withWatermark(watermark: Boolean) = IosEncodeRequest(ref, pattern, log, title, watermark, frame, source)

    /** What the shared frame draws from. */
    fun frameRequest() = FrameRequest(pattern, log, title, watermark, frame)
}
