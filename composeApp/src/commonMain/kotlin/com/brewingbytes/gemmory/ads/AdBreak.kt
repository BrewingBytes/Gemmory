package com.brewingbytes.gemmory.ads

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.brewingbytes.gemmory.copy.LocalWords
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.ui.GemColors
import com.brewingbytes.gemmory.ui.GemSheet
import com.brewingbytes.gemmory.ui.GemType
import com.brewingbytes.gemmory.ui.PrimaryButton
import kotlinx.coroutines.delay

const val HALFWAY_CONTINUE_TAG = "halfway-continue"

/**
 * The halfway ad break during play (1.1.2, ad-placements.md), given to the play canvas by the shell. iOS has none yet
 * (gemmory-ios.md, "Shipped on Android after the plan").
 */
interface AdBreak {
    /** The gem that took [ref] across a milestone: true when the break card should open (its ad is loaded and allowed). */
    suspend fun due(ref: CanvasRef): Boolean

    /** Continue on the card: the shell plays the ad; the canvas stays as it is underneath. */
    fun play(ref: CanvasRef)
}

/**
 * The break card (1.1.2): a sheet over the canvas, "A short break", one line saying an ad plays next, and Continue.
 * Never an ad on a tap: Continue, Back, a swipe or the scrim count only after [ARM_MS], so a tap already on its way to
 * the canvas when the card opens does nothing. After that each of them plays the ad (the card is its notice).
 */
@Composable
fun HalfwayBreakSheet(onContinue: () -> Unit) {
    val words = LocalWords.current
    var armed by remember { mutableStateOf(false) }
    val go by rememberUpdatedState(onContinue)
    LaunchedEffect(Unit) {
        delay(ARM_MS)
        armed = true
    }
    GemSheet(words.text("halfway_title"), onDismiss = { if (armed) go() }) {
        Text(
            words.text("halfway_body"),
            style = GemType.body,
            color = GemColors.TextMuted,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        PrimaryButton(words.text("halfway_continue"), { if (armed) go() }, Modifier.fillMaxWidth().testTag(HALFWAY_CONTINUE_TAG), enabled = armed)
    }
}

/** How long the break card ignores input after it opens. */
private const val ARM_MS = 500L
