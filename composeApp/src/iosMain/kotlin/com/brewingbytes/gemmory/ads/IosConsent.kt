package com.brewingbytes.gemmory.ads

import com.brewingbytes.gemmory.policy.ConsentModeV2
import com.brewingbytes.gemmory.storage.KeyValueStore
import com.brewingbytes.gemmory.telemetry.logEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import platform.Foundation.NSNumber
import platform.Foundation.NSUserDefaults

/**
 * Google's UMP SDK, implemented in the Swift shell (`UmpConsentForms` in `Telemetry.swift`), which presents its forms
 * over the app's window. Every callback comes on the main thread with null, or the error's description.
 */
interface ConsentForms {
    /** `requestConsentInfoUpdate` (not child-directed: adults only). */
    fun requestUpdate(done: (String?) -> Unit)

    /** `ConsentForm.loadAndPresentIfRequired`. */
    fun loadAndShowIfRequired(done: (String?) -> Unit)

    /** `ConsentForm.presentPrivacyOptionsForm`. */
    fun showPrivacyOptions(done: (String?) -> Unit)

    fun canRequestAds(): Boolean

    /** The consent status is `.required`: the form is needed and hasn't been answered. */
    fun statusRequired(): Boolean

    /** The consent status is `.notRequired`: outside the regulated regions. */
    fun statusNotRequired(): Boolean

    fun privacyOptionsRequired(): Boolean
}

/** The IAB TCF values UMP stores in the standard user defaults. */
interface TcfValues {
    /** `IABTCF_gdprApplies`: 1, 0, or null when unset. */
    fun gdprApplies(): Int?

    fun purposeConsents(): String?

    object Defaults : TcfValues {
        override fun gdprApplies(): Int? = (NSUserDefaults.standardUserDefaults.objectForKey("IABTCF_gdprApplies") as? NSNumber)?.intValue

        override fun purposeConsents(): String? = NSUserDefaults.standardUserDefaults.stringForKey("IABTCF_PurposeConsents")
    }
}

/**
 * UMP consent on iOS (design doc Consent R3-7; design D3 navigation map; gemmory-ios.md Stage 2), as Android's
 * `ConsentManager`, with the same rules and the same saved keys in the `consent` suite. The form shows on the first
 * launch only, where UMP requires it (EEA, UK, Switzerland), before anything else on screen; if it couldn't show then
 * (offline), a later launch shows it while it's still unanswered (ad-spots CEO D6). Until ads come (Stage 3) it is
 * Firebase Analytics' consent (Consent Mode v2) and Settings' Privacy choices; Apple's ATT prompt comes with the ads
 * (eng D16, design D8). Main thread.
 */
class IosConsent(
    private val forms: ConsentForms,
    private val prefs: KeyValueStore,
    private val tcf: TcfValues = TcfValues.Defaults,
) {
    private val _canRequestAds = MutableStateFlow(forms.canRequestAds())
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    /** Settings shows "Privacy choices" only when this is true (design D3). */
    private val _privacyOptionsRequired = MutableStateFlow(forms.privacyOptionsRequired())
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val _launchSettled = MutableStateFlow(false)

    /** This launch's consent update has ended, however it ended, so the saved choice is current. */
    val launchSettled: StateFlow<Boolean> = _launchSettled.asStateFlow()

    private val _consentMode = MutableStateFlow(readConsentMode())

    /** Consent Mode v2 flags from the UMP result, kept for Firebase Analytics. */
    val consentMode: StateFlow<ConsentModeV2> = _consentMode.asStateFlow()

    /**
     * Every launch refreshes the consent status. The first launch shows the form when it's required; a later launch
     * shows it again only while it was never answered (offline or a failed form on the first launch). A form that
     * showed, answered or not, isn't asked again here.
     */
    fun onLaunch() {
        val first = !prefs.getBoolean(KEY_FIRST_LAUNCH_DONE, false)
        val missed = prefs.getBoolean(KEY_FORM_MISSED, true)
        prefs.edit { putBoolean(KEY_FIRST_LAUNCH_DONE, true) }
        forms.requestUpdate { error ->
            if (error != null) {
                logEvent("consent info: $error")
                // Offline on the first launch (or still): its form couldn't show, so a later launch asks (CEO D6).
                if (first || missed) prefs.edit { putBoolean(KEY_FORM_MISSED, true) }
                publish()
                return@requestUpdate
            }
            val unanswered = forms.statusRequired()
            if (first || (missed && unanswered)) {
                forms.loadAndShowIfRequired { formError ->
                    if (formError != null) logEvent("consent form: $formError")
                    prefs.edit { putBoolean(KEY_FORM_MISSED, formError != null) }
                    publish()
                }
            } else {
                if (missed && !unanswered) prefs.edit { putBoolean(KEY_FORM_MISSED, false) }
                publish()
            }
        }
    }

    /** Settings "Privacy choices". */
    fun showPrivacyOptions() {
        forms.showPrivacyOptions { error ->
            if (error != null) logEvent("privacy options: $error")
            publish()
        }
    }

    /** After every consent update (each launch, the privacy options form). */
    private fun publish() {
        _canRequestAds.value = forms.canRequestAds()
        _privacyOptionsRequired.value = forms.privacyOptionsRequired()
        _consentMode.value = readConsentMode()
        _launchSettled.value = true
        logEvent("consent: canRequestAds=${_canRequestAds.value} privacyOptions=${_privacyOptionsRequired.value} mode=${_consentMode.value}")
    }

    /** Consent Mode from the TCF strings UMP stored. Outside the regulated regions all is granted. */
    private fun readConsentMode(): ConsentModeV2 {
        if (forms.statusNotRequired()) return ConsentModeV2.GRANTED
        val applies = when (tcf.gdprApplies()) {
            1 -> true
            0 -> false
            else -> null
        }
        return ConsentModeV2.fromTcf(applies, tcf.purposeConsents())
    }

    /** UI tests (`-skip-consent`): the first launch has passed and its form was answered, as Android's tests seed it. */
    fun skipFormForTest() = prefs.edit {
        putBoolean(KEY_FIRST_LAUNCH_DONE, true)
        putBoolean(KEY_FORM_MISSED, false)
    }

    internal companion object {
        const val KEY_FIRST_LAUNCH_DONE = "firstLaunchDone"

        /** The first launch's form couldn't show (offline, an error): a later launch shows it while unanswered (CEO D6). */
        const val KEY_FORM_MISSED = "formMissed"
    }
}

/** No UMP (the Kotlin tests' services): consent isn't required, as outside the regulated regions. */
object NoConsentForms : ConsentForms {
    override fun requestUpdate(done: (String?) -> Unit) = done(null)

    override fun loadAndShowIfRequired(done: (String?) -> Unit) = done(null)

    override fun showPrivacyOptions(done: (String?) -> Unit) = done(null)

    override fun canRequestAds(): Boolean = true

    override fun statusRequired(): Boolean = false

    override fun statusNotRequired(): Boolean = true

    override fun privacyOptionsRequired(): Boolean = false
}
