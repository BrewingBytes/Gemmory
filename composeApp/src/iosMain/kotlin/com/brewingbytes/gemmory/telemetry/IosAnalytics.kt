package com.brewingbytes.gemmory.telemetry

import com.brewingbytes.gemmory.policy.ConsentModeV2

/**
 * Firebase Analytics, implemented in the Swift shell (`FirebaseAnalyticsSink` in `Telemetry.swift`): the Firebase iOS
 * SDK comes from Swift Package Manager and has no Kotlin binding. Each call maps to one `Analytics` call. Main thread.
 */
interface AnalyticsSink {
    /** `Analytics.logEvent`: values are Strings or Longs ([AnalyticsEvent]). */
    fun logEvent(name: String, params: Map<String, Any>)

    fun setUserProperty(name: String, value: String)

    /** `Analytics.setConsent` with the four Consent Mode v2 types. */
    fun setConsent(analyticsStorage: Boolean, adStorage: Boolean, adUserData: Boolean, adPersonalization: Boolean)

    fun setCollectionEnabled(enabled: Boolean)
}

/**
 * Firebase Analytics on iOS (design doc → Analytics, R3-7), as Android's `FirebaseAnalyticsLogger`. Info.plist starts it
 * with collection off and every consent type denied; [consent] turns collection on only while analytics storage is
 * granted, so the metrics cover consented players only. No user id is ever set. The app wraps it in [ConsentFirst].
 */
class IosFirebaseAnalytics(private val sink: AnalyticsSink) : Analytics {
    override fun log(event: AnalyticsEvent) = sink.logEvent(event.name, event.params)

    override fun userProperty(name: String, value: String) = sink.setUserProperty(name, value)

    override fun consent(mode: ConsentModeV2) {
        val flags = Analytics.consentFlags(mode)
        sink.setConsent(
            analyticsStorage = flags.getValue("analytics_storage"),
            adStorage = flags.getValue("ad_storage"),
            adUserData = flags.getValue("ad_user_data"),
            adPersonalization = flags.getValue("ad_personalization"),
        )
        sink.setCollectionEnabled(mode.analyticsStorage)
    }
}
