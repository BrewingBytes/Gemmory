package com.brewingbytes.gemmory.billing

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.brewingbytes.gemmory.app.A11yTestSupport
import com.brewingbytes.gemmory.app.scannerValidator
import com.brewingbytes.gemmory.copy.strings
import com.brewingbytes.gemmory.policy.Products
import com.brewingbytes.gemmory.ui.GemmoryTheme
import com.brewingbytes.gemmory.ui.SHEET_LEAD_TAG
import com.brewingbytes.gemmory.ui.SHEET_TITLE_TAG
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

/**
 * The "Don't want ads?" sheet (1.0.9, ads-reminder.md design DR4-DR8): its copy, the state table (DR7) with each row's
 * enabled state and dismiss label, the callbacks, and the Accessibility Scanner in every state. Saves each state to
 * /data/local/tmp/ads-reminder/ for the PR.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class AdsReminderSheetTest {
    private val copy = BillingCopy(InstrumentationRegistry.getInstrumentation().targetContext.strings)

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var purchase by mutableStateOf<PurchaseUi>(PurchaseUi.Idle)
    private var price by mutableStateOf<Price?>(BillingBackends.fake.prices.removeAds)
    private var lead by mutableStateOf<String?>(null)
    private val events = mutableListOf<String>()

    @Before
    fun setUp() {
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        A11yTestSupport.shell("mkdir -p /data/local/tmp/ads-reminder")
        compose.setContent {
            GemmoryTheme {
                AdsReminderSheet(
                    lead = lead,
                    removeAdsPrice = price,
                    purchase = purchase,
                    onRemoveAds = { events += "remove_ads" },
                    onVip = { events += "vip" },
                    onClose = { events += "close:$it" },
                    onSucceeded = { events += "succeeded" },
                )
            }
        }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        Thread.sleep(400)
        A11yTestSupport.shell("screencap -p /data/local/tmp/ads-reminder/$name.png")
    }

    private fun waitForSheet() = compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag(ADS_REMINDER_DISMISS_TAG)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun readyStateCopyAndTaps() {
        lead = "1 fill added to your inventory."
        waitForSheet()
        compose.onNodeWithTag(SHEET_LEAD_TAG).assertTextEquals("1 fill added to your inventory.")
        compose.onNodeWithTag(SHEET_TITLE_TAG).assertTextEquals("Don't want ads?")
        compose.onNode(hasText("Videos you choose stay optional.", substring = true), useUnmergedTree = true).assertExists()
        compose.onNode(hasText("See VIP", substring = true), useUnmergedTree = true).assertExists()
        compose.onNode(hasText("Subscription: no ads at all", substring = true), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(ADS_REMINDER_DISMISS_TAG).assertTextEquals("Not now")
        // DR8: each row is one TalkBack button carrying its whole text (merged tree, review).
        compose.onNodeWithTag(ADS_REMINDER_REMOVE_TAG).assertTextContains("Videos you choose stay optional.", substring = true)
        compose.onNodeWithTag(ADS_REMINDER_VIP_TAG).assertTextContains("Subscription: no ads at all", substring = true)
        shot("1-ready-after-intro")
        compose.onNodeWithTag(ADS_REMINDER_REMOVE_TAG).performClick()
        compose.onNodeWithTag(ADS_REMINDER_VIP_TAG).performClick()
        compose.onNodeWithTag(ADS_REMINDER_DISMISS_TAG).performClick()
        assertEquals(listOf("remove_ads", "vip", "close:not_now"), events)
    }

    @Test
    fun theStateTable() {
        waitForSheet()
        shot("2-ready")

        purchase = PurchaseUi.Launching(Products.REMOVE_ADS)
        compose.waitForIdle()
        compose.onNode(hasText("Opening Google Play…", substring = true), useUnmergedTree = true).assertExists()
        compose.onNodeWithTag(ADS_REMINDER_REMOVE_TAG).assertIsNotEnabled()
        compose.onNodeWithTag(ADS_REMINDER_VIP_TAG).assertIsNotEnabled()
        shot("3-opening")

        purchase = PurchaseUi.Pending(Products.REMOVE_ADS)
        compose.waitForIdle()
        compose.onNodeWithTag(ADS_REMINDER_MESSAGE_TAG).assertTextEquals(copy.pending(Products.REMOVE_ADS))
        compose.onNodeWithTag(ADS_REMINDER_REMOVE_TAG).assertIsNotEnabled()
        compose.onNodeWithTag(ADS_REMINDER_VIP_TAG).assertIsEnabled()
        compose.onNodeWithTag(ADS_REMINDER_DISMISS_TAG).assertTextEquals("Close")
        shot("4-pending")

        purchase = PurchaseUi.Failed
        compose.waitForIdle()
        compose.onNodeWithTag(ADS_REMINDER_MESSAGE_TAG).assertTextEquals(copy.purchaseFailed)
        compose.onNodeWithTag(ADS_REMINDER_REMOVE_TAG).assertIsEnabled()
        shot("5-failed")
        compose.onNodeWithTag(ADS_REMINDER_DISMISS_TAG).performClick()
        assertEquals("close:after_failed", events.last())

        purchase = PurchaseUi.Idle
        price = null
        compose.waitForIdle()
        compose.onNodeWithTag(ADS_REMINDER_REMOVE_TAG).assertDoesNotExist()
        compose.onNodeWithTag(ADS_REMINDER_VIP_TAG).assertIsEnabled()
        shot("6-vip-only")

        purchase = PurchaseUi.Succeeded(Products.REMOVE_ADS)
        compose.waitForIdle()
        assertEquals("succeeded", events.last())
    }

    /** Back (like a swipe or the scrim) logs `dismiss`; after Play's error line, `after_failed` (review). */
    @Test
    fun backDismissesWithItsHow() {
        waitForSheet()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) { events.isNotEmpty() }
        assertEquals("close:dismiss", events.last())
    }

    @Test
    fun backAfterAFailureSaysSo() {
        purchase = PurchaseUi.Failed
        waitForSheet()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitUntil(5_000) { events.isNotEmpty() }
        assertEquals("close:after_failed", events.last())
    }

    @Test
    fun scannerCleanInEveryState() {
        waitForSheet()
        compose.enableAccessibilityChecks(scannerValidator())
        val states = listOf(
            PurchaseUi.Idle,
            PurchaseUi.Launching(Products.REMOVE_ADS),
            PurchaseUi.Pending(Products.REMOVE_ADS),
            PurchaseUi.Failed,
        )
        for (u in states) {
            purchase = u
            runCatching {
                compose.waitForIdle()
                compose.onAllNodes(isRoot()).tryPerformAccessibilityChecks()
            }.onFailure {
                A11yTestSupport.shell("screencap -p /data/local/tmp/ads-reminder/a11y-failure.png")
                throw AssertionError("$u", it)
            }
        }
    }
}
