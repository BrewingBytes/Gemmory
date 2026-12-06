package com.brewingbytes.gemmory.app

import com.brewingbytes.gemmory.storage.CanvasKind
import com.brewingbytes.gemmory.storage.CanvasRef
import com.brewingbytes.gemmory.telemetry.AnalyticsEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** `share_completed` from the iOS share sheet's completion, with Android's parameters (parity row, T65). */
class ShareReportTest {
    private val ref = CanvasRef(CanvasKind.BUNDLED, "starry_night")
    private val finished = ShareReport.of(ref, 60, 80, progress = false)

    @Test
    fun aClosedOrCancelledSheetLogsNothing() {
        assertNull(finished.completed(null, completed = false, feed = true))
        assertNull(finished.completed("com.apple.UIKit.activity.SaveToCameraRoll", completed = false, feed = false))
    }

    @Test
    fun aShareThatWentThroughLogsAndroidsEvent() {
        val event = finished.completed("com.apple.UIKit.activity.SaveToCameraRoll", completed = true, feed = true)
        assertEquals(AnalyticsEvent.shareCompleted(AnalyticsEvent.source(ref), AnalyticsEvent.size(ref, 60, 80), "finished", "full"), event)
    }

    @Test
    fun aFeedAppWithTheFeedCutIsFeed() {
        assertEquals("feed", finished.completed("com.zhiliaoapp.musically.ShareExtension", completed = true, feed = true)?.params?.get(AnalyticsEvent.CUT))
        assertEquals("feed", finished.completed("com.burbn.instagram.shareextension", completed = true, feed = true)?.params?.get(AnalyticsEvent.CUT))
        // No cut was made (a progress share, a picture): the feed app got the full video.
        assertEquals("full", finished.completed("com.google.ios.youtube.ShareExtension", completed = true, feed = false)?.params?.get(AnalyticsEvent.CUT))
    }

    @Test
    fun aProgressShareSaysSo() {
        val event = ShareReport.of(ref, 60, 80, progress = true).completed("com.apple.UIKit.activity.Message", completed = true, feed = false)
        assertEquals("progress", event?.params?.get(AnalyticsEvent.KIND))
    }
}
