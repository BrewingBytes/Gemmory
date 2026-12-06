package com.brewingbytes.gemmory.play

/**
 * One frame's visible cells as textured quads for a single `Canvas.drawVertices` (#117): each cell is 4 vertices
 * (top-left, top-right, bottom-right, bottom-left) in [positions], its sprite's atlas rect at the same spots in [texs],
 * and two triangles in [indices]. A batch holds at most [maxQuads] cells (16-bit indices cap it at [MAX_QUADS]); the
 * renderer draws a [full] batch and resets it. The arrays grow and are reused across frames.
 *
 * Android draws [ANDROID_QUADS] at most: Mali and PowerVR drivers crashed (SIGSEGV in `glDrawRangeElements` and
 * `gles_vertexp_copy_client_buffers`, copying the client-side vertex data) on the full 65,532-vertex batches, 1.0.6 to
 * 1.1.0 in Android vitals. iOS draws through Skia on Metal and keeps [MAX_QUADS].
 */
class CellQuads(val maxQuads: Int = MAX_QUADS) {
    init {
        require(maxQuads in 1..MAX_QUADS) { "maxQuads $maxQuads not in 1..$MAX_QUADS" }
    }

    var count = 0
        private set
    var positions = FloatArray(minOf(INITIAL, maxQuads) * FLOATS)
        private set
    var texs = FloatArray(minOf(INITIAL, maxQuads) * FLOATS)
        private set
    var indices = indicesFor(minOf(INITIAL, maxQuads))
        private set

    val full: Boolean get() = count == maxQuads

    /** The floats of [positions] (and [texs]) in use: drawVertices' vertexCount. */
    val floatCount: Int get() = count * FLOATS

    val indexCount: Int get() = count * INDICES

    fun reset() {
        count = 0
    }

    /** The quads written since the arrays last grew, so [zeroTail] only clears what an earlier batch left. */
    private var written = 0

    /**
     * Skia's `drawVertices` on iOS takes whole arrays, with no count (OV-8). Zeroes every quad past [count] that an
     * earlier batch wrote, so the arrays can be passed as they are: zeroed quads are degenerate triangles and draw
     * nothing. No array is copied per frame.
     */
    fun zeroTail() {
        if (written > count) {
            positions.fill(0f, count * FLOATS, written * FLOATS)
            texs.fill(0f, count * FLOATS, written * FLOATS)
        }
        written = count
    }

    /** Adds a [size] square cell at ([left], [top]) showing the [srcSize] square atlas rect at ([srcLeft], [srcTop]). */
    fun add(left: Float, top: Float, size: Float, srcLeft: Int, srcTop: Int, srcSize: Int) {
        check(count < maxQuads) { "batch full" }
        if (count * FLOATS == positions.size) grow()
        val i = count * FLOATS
        corners(positions, i, left, top, left + size, top + size)
        corners(texs, i, srcLeft.toFloat(), srcTop.toFloat(), (srcLeft + srcSize).toFloat(), (srcTop + srcSize).toFloat())
        count++
    }

    private fun grow() {
        val quads = minOf(maxQuads, positions.size / FLOATS * 2)
        // copyOf pads with zeros, so the new tail is already degenerate.
        positions = positions.copyOf(quads * FLOATS)
        texs = texs.copyOf(quads * FLOATS)
        indices = indicesFor(quads)
    }

    private fun corners(out: FloatArray, i: Int, l: Float, t: Float, r: Float, b: Float) {
        out[i] = l
        out[i + 1] = t
        out[i + 2] = r
        out[i + 3] = t
        out[i + 4] = r
        out[i + 5] = b
        out[i + 6] = l
        out[i + 7] = b
    }

    companion object {
        /** 4 vertices per quad, so the last vertex index is 65,535 at most (read unsigned). */
        const val MAX_QUADS = 16_383

        /** Android's batch: 8,192 vertices, 64 KB of positions and 64 KB of atlas coordinates per draw. */
        const val ANDROID_QUADS = 2_048
        private const val INITIAL = 1_024
        private const val FLOATS = 8
        private const val INDICES = 6

        private fun indicesFor(quads: Int) = ShortArray(quads * INDICES).also {
            for (q in 0 until quads) {
                val v = q * 4
                val i = q * INDICES
                it[i] = v.toShort()
                it[i + 1] = (v + 1).toShort()
                it[i + 2] = (v + 2).toShort()
                it[i + 3] = v.toShort()
                it[i + 4] = (v + 2).toShort()
                it[i + 5] = (v + 3).toShort()
            }
        }
    }
}
