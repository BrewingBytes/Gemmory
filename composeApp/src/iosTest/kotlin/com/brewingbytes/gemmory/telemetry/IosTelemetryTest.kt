package com.brewingbytes.gemmory.telemetry

import com.brewingbytes.gemmory.policy.ConsentModeV2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Firebase on iOS (T65, eng D15): what reaches Analytics and Crashlytics. */
class IosTelemetryTest {
    private class Sink : AnalyticsSink {
        val calls = mutableListOf<String>()

        override fun logEvent(name: String, params: Map<String, Any>) {
            calls += "event $name $params"
        }

        override fun setUserProperty(name: String, value: String) {
            calls += "property $name=$value"
        }

        override fun setConsent(analyticsStorage: Boolean, adStorage: Boolean, adUserData: Boolean, adPersonalization: Boolean) {
            calls += "consent $analyticsStorage $adStorage $adUserData $adPersonalization"
        }

        override fun setCollectionEnabled(enabled: Boolean) {
            calls += "collection $enabled"
        }
    }

    @Test
    fun nothingIsSentBeforeTheSavedConsent() {
        val sink = Sink()
        val analytics = ConsentFirst(IosFirebaseAnalytics(sink))
        analytics.log(AnalyticsEvent.firstLaunch)
        analytics.userProperty(AnalyticsEvent.TIER, "free")
        assertEquals(emptyList(), sink.calls)
        val denied = ConsentModeV2.fromTcf(true, "0000000000")
        analytics.consent(denied)
        analytics.log(AnalyticsEvent.firstLaunch)
        assertEquals(listOf("consent false false false false", "collection false", "event first_launch {}"), sink.calls)
    }

    @Test
    fun grantedConsentTurnsCollectionOnAndKeepsLongs() {
        val sink = Sink()
        val analytics = IosFirebaseAnalytics(sink)
        analytics.consent(ConsentModeV2.GRANTED)
        analytics.log(AnalyticsEvent("reminder_late", mapOf("minutes" to 125L)))
        assertEquals(listOf("consent true true true true", "collection true", "event reminder_late {minutes=125}"), sink.calls)
    }

    @Test
    fun aCrashReasonCarriesItsCausesWithoutPaths() {
        val error = IllegalStateException(
            "save failed",
            RuntimeException("open /var/mobile/Containers/Data/Application/AB/Library/canvases/photo/p1/save: EACCES"),
        )
        assertEquals("kotlin.IllegalStateException", KotlinCrash.name(error))
        assertEquals("save failed\nCaused by: kotlin.RuntimeException: open <path>: EACCES", KotlinCrash.reason(error))
        assertTrue(KotlinCrash.addresses(error).isNotEmpty(), "the Kotlin stack goes along")
    }
}
