package com.brewingbytes.gemmory.render

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.brewingbytes.gemmory.converter.Lab
import com.brewingbytes.gemmory.converter.PaletteColor
import com.brewingbytes.gemmory.converter.Pattern
import com.brewingbytes.gemmory.game.CanvasZoom
import com.brewingbytes.gemmory.play.CanvasViewport
import com.brewingbytes.gemmory.play.CellQuads
import com.brewingbytes.gemmory.ui.AppRenderAssets
import java.io.File
import kotlin.math.floor
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The play canvas's cell draws in small batches on the GPU (Android vitals, 1.0.6-1.1.0: Mali and PowerVR drivers
 * crashed in `glDrawRangeElements` on one 65,532-vertex `drawVertices`). The biggest canvas, 122×122, at the zoom that
 * puts the most cells through the batches (the floor of the raised view, below which the baked picture is drawn) and
 * at a numbered zoom: every frame draws at most [CellQuads.ANDROID_QUADS] cells per call, as many calls as the visible
 * cells need, and the split frame on the window's hardware surface matches the same frame drawn in software at the
 * hardware bar. Captures go to `cell-batches/` in the app's external files.
 */
@RunWith(AndroidJUnit4::class)
class CellBatchDeviceTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** 122×122 in 12 colors, in blocks and diagonals so a cell drawn in the wrong spot shows. */
    private val pattern = Pattern(
        width = SIDE,
        height = SIDE,
        palette = List(12) { i ->
            val argb = (0xFF shl 24) or ((40 + i * 17) shl 16) or ((200 - i * 13) shl 8) or (60 + (i * 37) % 180)
            PaletteColor(i + 1, argb, Lab(20.0 + i * 6, i * 3.0 - 15, 10.0 - i * 2))
        },
        cells = IntArray(SIDE * SIDE) { ((it % SIDE) / 7 + (it / SIDE) / 5 + (it % SIDE + it / SIDE) % 3) % 12 },
    )

    @Test
    fun theBiggestCanvasDrawsInSmallBatchesThatMatchSoftware() {
        val measurer = TextMeasurer(createFontFamilyResolver(context), Density(GoldenRender.DENSITY), LayoutDirection.Ltr)
        val cases = listOf(
            GoldenRender.CanvasCase("z8-half", "big", CanvasZoom.RAISED_MIN_DP, "dim", "half", "-"),
            GoldenRender.CanvasCase("z8-full", "big", CanvasZoom.RAISED_MIN_DP, "dim", "full", "-"),
            GoldenRender.CanvasCase("z28-empty", "big", 28f, "dim", "empty", "-"),
        )
        var case by mutableStateOf(cases.first())
        var batches = 0
        var largest = 0
        var visible = 0
        compose.setContent {
            Canvas(
                Modifier
                    .testTag(TAG)
                    .layout { measurable, _ ->
                        val placeable = measurable.measure(Constraints.fixed(GoldenRender.WIDTH, GoldenRender.HEIGHT))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    },
            ) {
                val drawn = case
                drawIntoCanvas { canvas ->
                    GoldenRender.draw(canvas, pattern, measurer, AppRenderAssets, drawn) { renderer, viewport ->
                        batches = renderer.lastFrameBatches
                        largest = renderer.lastFrameLargestBatch
                        visible = visibleCells(viewport)
                    }
                }
            }
        }
        val out = File(context.getExternalFilesDir(null), "cell-batches").apply { mkdirs() }
        val failures = mutableListOf<String>()
        for (c in cases) {
            case = c
            compose.waitForIdle()
            val hardware = compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
            val software = GoldenRender.render(pattern, measurer, AppRenderAssets, c).first.asAndroidBitmap()
            File(out, "${c.name}-hardware.png").outputStream().use { hardware.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(out, "${c.name}-software.png").outputStream().use { software.compress(Bitmap.CompressFormat.PNG, 100, it) }

            val expected = (visible + CellQuads.ANDROID_QUADS - 1) / CellQuads.ANDROID_QUADS
            assertTrue(largest <= CellQuads.ANDROID_QUADS, "${c.name}: a draw of $largest cells, over ${CellQuads.ANDROID_QUADS}")
            assertEquals(expected, batches, "${c.name}: $visible visible cells in $batches draws")
            if (c.zoomDp == CanvasZoom.RAISED_MIN_DP) assertTrue(batches >= 2, "${c.name}: the big canvas should need several draws")

            val w = GoldenRender.WIDTH
            val h = GoldenRender.HEIGHT
            val a = IntArray(w * h).also { software.getPixels(it, 0, w, 0, 0, w, h) }
            val b = IntArray(w * h).also { hardware.getPixels(it, 0, w, 0, 0, w, h) }
            val ssim = GoldenMath.ssim(a, b, w)
            val figures = "${c.name} cells=$visible draws=$batches largest=$largest ssim=${GoldenMath.fmt(ssim)}"
            Log.i("GemmoryBatches", "$figures ${if (ssim >= HARDWARE_SSIM) "pass" else "FAIL"}")
            if (ssim < HARDWARE_SSIM) failures += figures
        }
        assertTrue(failures.isEmpty(), "the split GPU frame differs from software:\n" + failures.joinToString("\n"))
    }

    /** The cells the renderer walks for [viewport], by its own bounds. */
    private fun visibleCells(viewport: CanvasViewport): Int {
        val cell = viewport.cellPx
        val col0 = maxOf(0, floor(-viewport.offsetX / cell).toInt())
        val col1 = minOf(SIDE - 1, floor((viewport.width - viewport.offsetX) / cell).toInt())
        val row0 = maxOf(0, floor(-viewport.offsetY / cell).toInt())
        val row1 = minOf(SIDE - 1, floor((viewport.height - viewport.offsetY) / cell).toInt())
        return (col1 - col0 + 1) * (row1 - row0 + 1)
    }

    private companion object {
        const val TAG = "cell-batches"
        const val SIDE = 122

        /** As HardwareCanvasGoldenTest: GPU against software, a little filtering apart. */
        const val HARDWARE_SSIM = 0.97
    }
}
