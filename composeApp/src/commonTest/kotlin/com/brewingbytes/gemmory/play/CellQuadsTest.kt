package com.brewingbytes.gemmory.play

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CellQuadsTest {
    @Test
    fun aQuadCoversTheCellAndSamplesTheSpriteRectTheOldDrawBitmapUsed() {
        val quads = CellQuads()
        // Atlas at 20px: pitch 22, 12 per row, 1px padding. Slot 5 SELECTED is index 17: column 5, row 1.
        val index = 5 * SpriteCache.KINDS + SpriteKind.SELECTED.ordinal
        val srcLeft = (index % 12) * 22 + 1
        val srcTop = (index / 12) * 22 + 1
        quads.add(left = -3.5f, top = 40f, size = 19.5f, srcLeft = srcLeft, srcTop = srcTop, srcSize = 20)

        assertEquals(1, quads.count)
        assertEquals(8, quads.floatCount)
        assertEquals(6, quads.indexCount)
        assertContentEquals(
            floatArrayOf(-3.5f, 40f, 16f, 40f, 16f, 59.5f, -3.5f, 59.5f),
            quads.positions.copyOf(8),
        )
        assertContentEquals(floatArrayOf(111f, 23f, 131f, 23f, 131f, 43f, 111f, 43f), quads.texs.copyOf(8))
    }

    @Test
    fun eachQuadIsTwoTrianglesOverItsOwnFourVertices() {
        val quads = CellQuads()
        repeat(3) { quads.add(it * 10f, 0f, 10f, 0, 0, 8) }
        assertContentEquals(
            shortArrayOf(0, 1, 2, 0, 2, 3, 4, 5, 6, 4, 6, 7, 8, 9, 10, 8, 10, 11),
            quads.indices.copyOf(quads.indexCount),
        )
    }

    @Test
    fun resetEmptiesTheBatchAndTheNextQuadStartsAtZero() {
        val quads = CellQuads()
        quads.add(0f, 0f, 10f, 0, 0, 8)
        quads.add(10f, 0f, 10f, 0, 0, 8)
        quads.reset()
        assertEquals(0, quads.count)
        quads.add(5f, 6f, 10f, 1, 1, 8)
        assertEquals(1, quads.count)
        assertEquals(5f, quads.positions[0])
        assertEquals(6f, quads.positions[1])
    }

    @Test
    fun growingKeepsEarlierQuadsAndAFullBatchStaysWithin16BitIndices() {
        val quads = CellQuads()
        repeat(CellQuads.MAX_QUADS) { quads.add(it.toFloat(), 0f, 1f, it % 100, 0, 1) }

        assertTrue(quads.full)
        assertEquals(0f, quads.positions[0])
        assertEquals(1_500f, quads.positions[1_500 * 8])
        assertEquals(83f, quads.texs[(CellQuads.MAX_QUADS - 1) * 8 + 2])
        val last = quads.indices[quads.indexCount - 1].toInt() and 0xFFFF
        assertEquals(CellQuads.MAX_QUADS * 4 - 1, last)
        assertTrue(last <= 0xFFFF)
        assertFailsWith<IllegalStateException> { quads.add(0f, 0f, 1f, 0, 0, 1) }

        quads.reset()
        assertFalse(quads.full)
    }

    // Android vitals 1.0.6-1.1.0: Mali and PowerVR drivers crashed in glDrawRangeElements copying a full 65,532-vertex
    // batch. Android now draws CellQuads.ANDROID_QUADS at most; these pin that and every draw's bounds.

    @Test
    fun androidBatchesAreAFewThousandQuadsWellUnderTheDriverCrash() {
        assertEquals(2_048, CellQuads.ANDROID_QUADS)
        val quads = CellQuads(CellQuads.ANDROID_QUADS)
        repeat(CellQuads.ANDROID_QUADS) { quads.add(it.toFloat(), 0f, 1f, 0, 0, 1) }
        assertTrue(quads.full, "full at the Android cap, not at 16,383")
        assertEquals(8_192, quads.floatCount / 2, "vertices in one draw")
        assertFailsWith<IllegalStateException> { quads.add(0f, 0f, 1f, 0, 0, 1) }
    }

    @Test
    fun theArraysNeverGrowPastTheBatch() {
        val small = CellQuads(300)
        assertEquals(300 * 8, small.positions.size, "starts at the batch when it's under the initial 1,024")
        repeat(300) { small.add(0f, 0f, 1f, 0, 0, 1) }
        assertEquals(300 * 8, small.positions.size)

        val android = CellQuads(CellQuads.ANDROID_QUADS)
        repeat(CellQuads.ANDROID_QUADS) { android.add(0f, 0f, 1f, 0, 0, 1) }
        assertEquals(CellQuads.ANDROID_QUADS * 8, android.positions.size, "grown to the batch, not doubled past it")
        assertEquals(CellQuads.ANDROID_QUADS * 8, android.texs.size)
        assertEquals(CellQuads.ANDROID_QUADS * 6, android.indices.size)
    }

    @Test
    fun aBatchOutsideOneTo16BitIndicesIsRefused() {
        assertFailsWith<IllegalArgumentException> { CellQuads(0) }
        assertFailsWith<IllegalArgumentException> { CellQuads(CellQuads.MAX_QUADS + 1) }
        CellQuads(1)
        CellQuads(CellQuads.MAX_QUADS)
    }

    /**
     * The biggest canvas (122x122) all on screen, drawn as the renderers draw it (draw on full, then once at the end),
     * at Android's batch and at iOS's: every draw passes in-bounds counts, every index names one of its own vertices,
     * and the cells come out once each, in order.
     */
    @Test
    fun theBiggestCanvasSplitsIntoDrawsThatStayInBounds() {
        val cells = 122 * 122
        for (batch in listOf(CellQuads.ANDROID_QUADS, CellQuads.MAX_QUADS)) {
            val quads = CellQuads(batch)
            val draws = mutableListOf<Int>()
            var next = 0
            fun draw() {
                if (quads.count == 0) return
                checkDraw(quads)
                for (q in 0 until quads.count) assertEquals((next + q).toFloat(), quads.positions[q * 8], "cell order")
                next += quads.count
                draws += quads.count
                quads.reset()
            }
            for (cell in 0 until cells) {
                quads.add(cell.toFloat(), 0f, 1f, 0, 0, 1)
                if (quads.full) draw()
            }
            draw()

            assertEquals(cells, next, "every cell drawn once")
            assertEquals((cells + batch - 1) / batch, draws.size, "draws at $batch")
            assertTrue(draws.all { it <= batch }, "no draw over $batch: $draws")
        }
    }

    @Test
    fun everyBatchSizeKeepsItsIndicesInsideItsVertices() {
        for (count in listOf(1, 2, 1_023, 1_024, 1_025, 2_047, 2_048)) {
            val quads = CellQuads(CellQuads.ANDROID_QUADS)
            repeat(count) { quads.add(it.toFloat(), 0f, 1f, 0, 0, 1) }
            checkDraw(quads)
        }
    }

    /** What drawVertices is handed: counts inside the arrays, and no index at or past vertexCount / 2. */
    private fun checkDraw(quads: CellQuads) {
        val vertices = quads.floatCount / 2
        assertEquals(quads.count * 4, vertices)
        assertEquals(quads.count * 6, quads.indexCount)
        assertTrue(quads.floatCount <= quads.positions.size && quads.floatCount <= quads.texs.size, "vertex floats in the arrays")
        assertTrue(quads.indexCount <= quads.indices.size, "indices in the array")
        var max = -1
        for (i in 0 until quads.indexCount) max = maxOf(max, quads.indices[i].toInt() and 0xFFFF)
        assertEquals(vertices - 1, max, "the last index is the last vertex, and none is past it")
        assertTrue(max < 0xFFFF, "never the GLES 3 primitive-restart index")
    }
}
