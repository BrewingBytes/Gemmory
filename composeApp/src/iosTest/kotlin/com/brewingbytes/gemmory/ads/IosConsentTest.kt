package com.brewingbytes.gemmory.ads

import com.brewingbytes.gemmory.policy.ConsentModeV2
import com.brewingbytes.gemmory.storage.DefaultsStore
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import platform.Foundation.NSUUID
import platform.Foundation.NSUserDefaults

/** iOS consent follows Android's `ConsentManager` rules (R3-7, ad-spots CEO D6), over a fake UMP. */
class IosConsentTest {
    private val suite = "com.brewingbytes.gemmory.test-" + NSUUID().UUIDString
    private val prefs = DefaultsStore("consent", suite)

    @AfterTest
    fun cleanUp() {
        NSUserDefaults.standardUserDefaults.removePersistentDomainForName(suite)
    }

    private class FakeUmp(
        var required: Boolean = true,
        var notRequired: Boolean = false,
        var updateError: String? = null,
        var formError: String? = null,
        var privacyOptions: Boolean = false,
    ) : ConsentForms {
        var updates = 0
        var forms = 0
        var privacyForms = 0

        override fun requestUpdate(done: (String?) -> Unit) {
            updates++
            done(updateError)
        }

        override fun loadAndShowIfRequired(done: (String?) -> Unit) {
            forms++
            if (formError == null) required = false
            done(formError)
        }

        override fun showPrivacyOptions(done: (String?) -> Unit) {
            privacyForms++
            done(null)
        }

        override fun canRequestAds(): Boolean = !required

        override fun statusRequired(): Boolean = required

        override fun statusNotRequired(): Boolean = notRequired

        override fun privacyOptionsRequired(): Boolean = privacyOptions
    }

    private class Tcf(var applies: Int? = null, var purposes: String? = null) : TcfValues {
        override fun gdprApplies(): Int? = applies

        override fun purposeConsents(): String? = purposes
    }

    @Test
    fun theFirstLaunchShowsTheFormAndALaterOneDoesNot() {
        val ump = FakeUmp()
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(1, ump.forms)
        // Answered: the next launch only refreshes.
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(2, ump.updates)
        assertEquals(1, ump.forms)
    }

    @Test
    fun anOfflineFirstLaunchAsksOnALaterLaunchWhileUnanswered() {
        val ump = FakeUmp(updateError = "offline")
        val first = IosConsent(ump, prefs, Tcf())
        first.onLaunch()
        assertEquals(0, ump.forms)
        assertTrue(first.launchSettled.value, "an error still settles the launch")
        ump.updateError = null
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(1, ump.forms)
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(1, ump.forms, "answered on the second launch, never asked again")
    }

    @Test
    fun aFormThatFailedIsAskedAgainOnlyWhileUnanswered() {
        val ump = FakeUmp(formError = "no form")
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(1, ump.forms)
        ump.formError = null
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(2, ump.forms)
        IosConsent(ump, prefs, Tcf()).onLaunch()
        assertEquals(2, ump.forms)
    }

    @Test
    fun outsideTheRegulatedRegionsEverythingIsGranted() {
        val ump = FakeUmp(required = false, notRequired = true)
        val consent = IosConsent(ump, prefs, Tcf(applies = 1, purposes = "0000000000"))
        consent.onLaunch()
        assertEquals(ConsentModeV2.GRANTED, consent.consentMode.value)
    }

    @Test
    fun theTcfAnswerDecidesConsentModeAndAnalyticsStorage() {
        val tcf = Tcf(applies = 1, purposes = "0000000000")
        val ump = FakeUmp(required = false)
        val consent = IosConsent(ump, prefs, tcf)
        consent.onLaunch()
        assertFalse(consent.consentMode.value.analyticsStorage, "purposes declined")
        tcf.purposes = "1111111111"
        consent.showPrivacyOptions()
        assertEquals(1, ump.privacyForms)
        assertEquals(ConsentModeV2.fromTcf(true, "1111111111"), consent.consentMode.value)
        assertTrue(consent.consentMode.value.analyticsStorage)
    }

    @Test
    fun privacyChoicesFollowUmp() {
        val ump = FakeUmp(required = false, privacyOptions = true)
        val consent = IosConsent(ump, prefs, Tcf())
        consent.onLaunch()
        assertTrue(consent.privacyOptionsRequired.value)
    }

    @Test
    fun uiTestsSkipTheFirstLaunchForm() {
        val ump = FakeUmp()
        val consent = IosConsent(ump, prefs, Tcf())
        consent.skipFormForTest()
        consent.onLaunch()
        assertEquals(0, ump.forms)
        assertTrue(consent.launchSettled.value)
    }
}
