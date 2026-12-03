package com.brewingbytes.gemmory.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brewingbytes.gemmory.app.LocalAppGraph
import com.brewingbytes.gemmory.copy.LocalWords
import com.brewingbytes.gemmory.play.CellColors
import com.brewingbytes.gemmory.play.CoachHints
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import com.brewingbytes.gemmory.ui.AppTopBar
import com.brewingbytes.gemmory.ui.GemColors
import com.brewingbytes.gemmory.ui.GemType
import com.brewingbytes.gemmory.ui.LocalFelt
import com.brewingbytes.gemmory.ui.QuietButton
import com.brewingbytes.gemmory.ui.feltGround

const val HOW_TO_PLAY_TAG = "how-to-play"
const val SHOW_TIPS_TAG = "how-show-tips"
const val TIPS_RESET_TAG = "how-tips-reset"

/**
 * How to play (#211, design system → How to play): five steps, each led by a numbered cell drawn like an unplaced
 * canvas cell, then Show tips again (the first-time hints, [CoachHints], show again on the next canvas) and six
 * questions. Static, shared UI; opened from Settings.
 */
@Composable
fun HowToPlayScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val words = LocalWords.current
    var reset by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .feltGround(LocalFelt.current.ground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag(HOW_TO_PLAY_TAG),
    ) {
        AppTopBar(words.text("how_title"), onBack)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .widthIn(max = 600.dp),
        ) {
            STEPS.forEachIndexed { i, step ->
                Step(
                    number = i + 1,
                    hue = step.hue,
                    title = words.text(step.title),
                    body = words.text(step.body),
                    a11yStep = words.text("how_step_a11y", i + 1, STEPS.size),
                )
            }
            Spacer(Modifier.height(8.dp))
            QuietButton(
                words.text("how_show_tips"),
                onClick = {
                    CoachHints.forgetShown(graph.services.keyValue(CoachHints.FILE))
                    graph.analytics.log(AnalyticsEvent.tipsReset)
                    reset = true
                },
                modifier = Modifier.testTag(SHOW_TIPS_TAG),
            )
            if (reset) {
                Text(
                    words.text("how_tips_reset"),
                    style = GemType.body,
                    color = GemColors.Bone,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .testTag(TIPS_RESET_TAG)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Spacer(Modifier.height(32.dp))
            Text(
                words.text("faq_title"),
                style = GemType.display,
                color = GemColors.Bone,
                modifier = Modifier.semantics { heading() },
            )
            for ((question, answer) in FAQ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    words.text(question),
                    style = GemType.button,
                    color = GemColors.Bone,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(4.dp))
                Text(words.text(answer), style = GemType.body, color = GemColors.Bone)
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** One step: the numbered cell, its title and its line, read as one node ("Step 2 of 5. Zoom in. …"). */
@Composable
private fun Step(number: Int, hue: Int, title: String, body: String, a11yStep: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        NumberedCell(number, hue, Modifier.semantics { contentDescription = a11yStep })
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = GemType.button, color = GemColors.Bone)
            Spacer(Modifier.height(2.dp))
            Text(body, style = GemType.body, color = GemColors.Bone)
        }
    }
}

/**
 * A 44dp cell as the canvas draws an unplaced one (design system, Canvas cell colors): the color mixed 78% toward
 * bone, its right and bottom seam 8% darker, the number in on-bone Atkinson Hyperlegible Mono.
 */
@Composable
private fun NumberedCell(number: Int, hue: Int, modifier: Modifier = Modifier) {
    val tint = CellColors.mix(hue, CellColors.BONE, CellColors.UNPLACED_TINT)
    val seam = CellColors.shade(tint, 0.92f)
    Box(
        modifier
            .size(44.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(seam))
            .padding(end = 1.dp, bottom = 1.dp),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(tint)).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", style = GemType.mono.copy(fontSize = 20.sp), color = Color(CellColors.ON_BONE))
        }
    }
}

private class HowStep(val title: String, val body: String, val hue: Int)

/** The five steps, each with a gem color for its cell: ruby, amber, jade, sapphire, amethyst. */
private val STEPS = listOf(
    HowStep("how_step1_title", "how_step1_body", 0xFFB5475A.toInt()),
    HowStep("how_step2_title", "how_step2_body", 0xFFE0A24A.toInt()),
    HowStep("how_step3_title", "how_step3_body", 0xFF4FA07A.toInt()),
    HowStep("how_step4_title", "how_step4_body", 0xFF4A6FB5.toInt()),
    HowStep("how_step5_title", "how_step5_body", 0xFF8A5AB5.toInt()),
)

/** The questions and their answers, in order. */
private val FAQ = listOf(
    "faq_q1" to "faq_a1",
    "faq_q2" to "faq_a2",
    "faq_q3" to "faq_a3",
    "faq_q4" to "faq_a4",
    "faq_q5" to "faq_a5",
    "faq_q6" to "faq_a6",
)
