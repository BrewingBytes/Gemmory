package com.brewingbytes.gemmory.photo

import com.brewingbytes.gemmory.converter.AspectRatio
import kotlin.test.Test
import kotlin.test.assertTrue

class CropRectTest {
    /** 1.0.7 crash: at zoom 1 a 4:3 frame on a wider photo rounded a hair taller than it, and the clamp threw. */
    @Test
    fun aFullHeightCropNeverOvershootsThePhoto() {
        listOf(70 to 50, 1000 to 490, 1600 to 490, 4000 to 3000, 50 to 70, 490 to 1000).forEach { (width, height) ->
            AspectRatio.entries.forEach { ratio ->
                listOf(0f, 0.5f, 1f).forEach { center ->
                    val rect = cropRect(width, height, ratio, CropView(zoom = 1f, centerX = center, centerY = center))
                    assertTrue(
                        rect.left >= 0 && rect.top >= 0 && rect.right <= width && rect.bottom <= height && !rect.isEmpty,
                        "$width x $height $ratio at $center: $rect",
                    )
                }
            }
        }
    }
}
