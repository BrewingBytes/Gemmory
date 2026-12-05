package com.brewingbytes.gemmory.share

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * What the player last touched to share (design D5): the Completion Share button, the canvas's share icon or a gallery
 * tile (its ⋮ menu has closed by the time the sheet opens). The iPad share sheet is a popover anchored there; Android's
 * share sheet ignores it. In window pixels; null until a share control was touched (a screen reader's action then
 * anchors the popover at the middle of the screen).
 */
object ShareAnchor {
    var last: Rect? = null
        private set

    /** For tests and a share started without a touch. */
    fun set(bounds: Rect?) {
        last = bounds
    }
}

/** Marks a share control: a touch on it makes its bounds the [ShareAnchor]. Never consumes the touch. */
fun Modifier.shareAnchor(): Modifier = composed {
    var bounds by remember { mutableStateOf<Rect?>(null) }
    onGloballyPositioned { bounds = it.boundsInWindow() }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                ShareAnchor.set(bounds)
            }
        }
}
