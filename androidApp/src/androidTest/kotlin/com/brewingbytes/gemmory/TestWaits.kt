package com.brewingbytes.gemmory

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick

/**
 * How long a test waits for something that has to load: the gallery's tiles, a photo canvas's tile, the play canvas
 * laid out. A cold process on a fresh or busy emulator can take well past 10s to list the gallery (2026-11-23, #172:
 * 5s and 10s waits failed on main and on the branch alike), and a wait ends as soon as its condition holds, so a long
 * one costs nothing when the app is quick. Waits that time something the player sees (a chip going after 8s, a hold)
 * keep their own bounds.
 */
const val LOAD_WAIT_MS = 30_000L

/** Taps the gallery's My Photos tab once the gallery is up (a cold gallery can still be listing when a test starts). */
fun ComposeTestRule.openMyPhotos() {
    waitUntil("the My Photos tab", LOAD_WAIT_MS) { onAllNodes(hasText("My Photos")).fetchSemanticsNodes().isNotEmpty() }
    onNode(hasText("My Photos")).performClick()
}

/**
 * Waits up to [ms] of wall-clock time for [condition]. With the v2 rules `waitUntil` measures its timeout on the test's
 * main clock, which jumps ahead while the app animates: `MusicFlowTest`'s 30s launch wait ran out after 8.4 real
 * seconds on a cold gallery (2026-12-06). Use this where the app itself has to load: a cold launch.
 */
fun ComposeTestRule.waitForLoad(description: String, ms: Long = LOAD_WAIT_MS, condition: () -> Boolean) {
    val end = SystemClock.uptimeMillis() + ms
    while (true) {
        waitForIdle()
        if (condition()) return
        if (SystemClock.uptimeMillis() > end) {
            recordScreen(description)
            throw ComposeTimeoutException("$description: not after $ms ms of real time (screen in wait-timeouts/)")
        }
        Thread.sleep(100)
    }
}

/** What was on screen when a load wait ran out: the activities by stage, the compose trees, a screenshot. */
private fun ComposeTestRule.recordScreen(description: String) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val out = File(instrumentation.targetContext.getExternalFilesDir(null), "wait-timeouts").apply { mkdirs() }
    val name = description.replace(Regex("[^A-Za-z0-9]+"), "-")
    val stages = StringBuilder()
    instrumentation.runOnMainSync {
        for (stage in Stage.entries) {
            val activities = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage)
            if (activities.isNotEmpty()) stages.append("$stage: ${activities.joinToString { it.javaClass.simpleName }}\n")
        }
    }
    val trees = runCatching { onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = 12) }.getOrElse { "no tree: $it" }
    File(out, "$name.txt").writeText("$stages\n$trees")
    Log.e("GemmoryWait", "$description timed out\n$stages\n$trees")
    runCatching {
        instrumentation.uiAutomation.takeScreenshot()?.let { shot ->
            File(out, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
