package com.brewingbytes.gemmory.render

import com.brewingbytes.gemmory.play.CellQuads
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.nativePaint
import android.graphics.Bitmap

internal actual fun bakedBitmap(width: Int, height: Int): BakedBitmap = AndroidBakedBitmap(width, height)

private class AndroidBakedBitmap(private val width: Int, height: Int) : BakedBitmap {
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    override val image: ImageBitmap = bitmap.asImageBitmap()

    override fun setAll(pixels: IntArray) = bitmap.setPixels(pixels, 0, width, 0, 0, width, bitmap.height)

    override fun set(cell: Int, argb: Int) = bitmap.setPixel(cell % width, cell / width, argb)
}

internal actual val cellBatchQuads: Int = CellQuads.ANDROID_QUADS

internal actual fun drawCellBatch(canvas: Canvas, quads: CellQuads, paint: Paint) {
    if (quads.count == 0) return
    canvas.nativeCanvas.drawVertices(
        android.graphics.Canvas.VertexMode.TRIANGLES, quads.floatCount, quads.positions, 0, quads.texs, 0, null, 0,
        quads.indices, 0, quads.indexCount, paint.nativePaint,
    )
}

internal actual fun Paint.blurMask(radiusPx: Float) {
    nativePaint.maskFilter = android.graphics.BlurMaskFilter(radiusPx, android.graphics.BlurMaskFilter.Blur.NORMAL)
}

internal actual fun ImageBitmap.encodePng(): ByteArray =
    java.io.ByteArrayOutputStream().also { asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

internal actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()?.asImageBitmap()
